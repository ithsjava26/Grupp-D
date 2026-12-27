package se.iths;

import com.mongodb.client.MongoCollection;
import org.bson.Document;
import redis.clients.jedis.Jedis;

import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;

public class Menu {
    static void main() {
        String uri = "mongodb://localhost:27017";
        String databaseName = "GruppD";

        // Ansluter till både MongoDB och Redis
        try (MongoConnection mongoConnection = new MongoConnection(uri, databaseName);
             Jedis jedis = RedisConnection.connect()) {

            // Skapar objekt för dokumenthantering och filimport
            DocumentRepository documentRepository = new DocumentRepository(mongoConnection.getDatabase());
            MongoCollection<Document> documents = documentRepository.getDocuments();
            FileImportService fileImportService = new FileImportService(documentRepository);

            SearchService searchService = new SearchService();

            // Skapar objekt för vektorsökning
            VectorSearchService vectorSearchService = new VectorSearchService(mongoConnection.getDatabase());

            // Skapar CacheService med Redis-anslutningen
            CacheService cacheService = new CacheService(jedis);

            Scanner sc = new Scanner(System.in);

            // Skapa textindex när programmet startar.
            searchService.createTextIndex(documents);

            // Se till att befintliga dokument har vektorchunks.
            if (ensureVectorChunks(documents, vectorSearchService)) {
                cacheService.invalidateCache();
            }

            boolean running = true;
            while (running) {
                System.out.println("\n1. Importera fil eller katalog från datorn till MongoDB");
                System.out.println("2. Fulltextsökning");
                System.out.println("3. Vektorsökning");
                System.out.println("4. Visa sökhistorik");
                System.out.println("5. Visa hela dokumentet");
                System.out.println("6. Avsluta");
                System.out.print("Välj ett alternativ: ");

                String choice = sc.nextLine().trim();

                switch (choice) {
                    case "1" -> {
                        System.out.print("Ange sökväg till en fil eller katalog: ");
                        String path = sc.nextLine().trim();

                        if (path.isBlank()) {
                            System.out.println("Sökvägen får inte vara tom.");
                            break;
                        }

                        List<FileImportService.ImportResult> results;
                        try {
                            results = fileImportService.importPath(Path.of(path));
                        } catch (IllegalArgumentException e) {
                            System.out.println("Ogiltig sökväg: " + e.getMessage());
                            break;
                        }

                        boolean documentsChanged = false;
                        for (FileImportService.ImportResult result : results) {
                            System.out.println(result);
                            if (result.status() == FileImportService.Status.IMPORTED
                                    || result.status() == FileImportService.Status.UPDATED) {
                                documentsChanged = true;
                            }
                        }

                        // Skapa eller uppdatera vektorer för dokument som ändrats vid importen.
                        boolean vectorsChanged = ensureVectorChunks(documents, vectorSearchService);
                        if (documentsChanged || vectorsChanged) {
                            cacheService.invalidateCache();
                            System.out.println("Cachen har invaliderats.");
                        }
                    }
                    case "2", "3" -> {
                        System.out.print("Vad vill du söka efter? ");
                        String query = sc.nextLine().trim();

                        if (query.isBlank()) {
                            System.out.println("Sökfrågan får inte vara tom.");
                            break;
                        }

                        long searchCount = cacheService.incrementSearchCount();
                        System.out.println("Antal sökningar: " + searchCount);
                        cacheService.addSearchHistory(query);

                        String searchType = choice.equals("2") ? "fulltext" : "vector";
                        String cacheKey = "gruppd:" + searchType + ":" + query;
                        String searchResult = cacheService.get(cacheKey);

                        if (searchResult == null) {
                            if (choice.equals("2")) {
                                searchResult = searchService.fullTextSearch(documents, query);
                            } else {
                                List<VectorSearchService.SearchHit> hits =
                                        vectorSearchService.search(query, 5);
                                StringBuilder result = new StringBuilder();

                                for (VectorSearchService.SearchHit hit : hits) {
                                    result.append("Fil: ").append(hit.filename()).append("\n")
                                            .append("Chunk: ").append(hit.chunkIndex()).append("\n")
                                            .append("Likhetspoäng: ").append(hit.score()).append("\n")
                                            .append(hit.text()).append("\n\n");
                                }
                                searchResult = result.toString();
                            }

                            if (searchResult.isBlank()) {
                                searchResult = "Inga sökresultat hittades.";
                            }
                            cacheService.save(cacheKey, searchResult);
                        } else {
                            System.out.println("Resultatet hämtades från Redis-cachen.");
                        }

                        System.out.println(searchResult);
                    }
                    case "4" -> {
                        List<String> history = cacheService.getSearchHistory();
                        if (history.isEmpty()) {
                            System.out.println("Det finns ingen sökhistorik ännu.");
                        } else {
                            System.out.println("Tidigare sökningar:");
                            for (String search : history) {
                                System.out.println(search);
                            }
                        }
                    }
                    case "5" -> {
                        System.out.print("Ange dokumentets filnamn (till exempel Katt.txt): ");
                        String filename = sc.nextLine().trim();
                        boolean found = false;

                        for (Document document : documents.find(new Document("filename", filename))) {
                            found = true;
                            System.out.println("\nFil: " + document.getString("filename"));
                            System.out.println("Sökväg: " + document.getString("path"));
                            System.out.println("\nHela innehållet:\n" + document.getString("content"));
                        }

                        if (!found) {
                            System.out.println("Hittade inget dokument med det filnamnet.");
                        }
                    }
                    case "6" -> {
                        running = false;
                        System.out.println("Programmet avslutas.");
                    }
                    default -> System.out.println("Ogiltigt val. Välj ett alternativ mellan 1 och 6.");
                }
            }
        } catch (Exception e) {
            System.out.println("Ett fel uppstod: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static boolean ensureVectorChunks(
            MongoCollection<Document> documents,
            VectorSearchService vectorSearchService) {

        boolean vectorsChanged = false;

        for (Document document : documents.find()) {
            Object documentId = document.get("_id");
            String filename = document.getString("filename");
            String content = document.getString("content");
            String hash = document.getString("hash");

            if (documentId == null || filename == null || content == null || hash == null) {
                continue;
            }

            if (!vectorSearchService.hasCurrentChunks(documentId, hash)) {
                int chunkCount = vectorSearchService.storeChunks(
                        documentId, filename, content, hash);
                System.out.println("Vektoriserade " + filename
                        + " (" + chunkCount + " chunks).");
                vectorsChanged = true;
            }
        }

        return vectorsChanged;
    }
}