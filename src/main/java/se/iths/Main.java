
package se.iths;
// Startar programmet och hanterar användarens kommandon.

import com.mongodb.client.MongoCollection;
import org.bson.Document;

import java.util.Scanner;

import redis.clients.jedis.Jedis;

import java.nio.file.Path;
import java.util.List;

public class Main {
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

            // Användaren anger vilken fil eller katalog som ska importeras
            Scanner sc = new Scanner(System.in);
            System.out.println("Ange sökväg till fil eller katalog:");
            String path = sc.nextLine();

            List<FileImportService.ImportResult> results =
                    fileImportService.importPath(Path.of(path));

            // Kontrollerar om något dokument har importerats eller uppdaterats
            boolean documentsChanged = false;

            for (FileImportService.ImportResult result : results) {
                System.out.println(result);

                if (result.status() == FileImportService.Status.IMPORTED ||
                        result.status() == FileImportService.Status.UPDATED) {

                    documentsChanged = true;
                }
            }

            // Invaliderar cachen en gång efter avslutad import
            if (documentsChanged) {
                cacheService.invalidateCache();
                System.out.println("Cachen har invaliderats!");
            }

            searchService.createTextIndex(documents);
            System.out.println("Textindex är redo!");

            // Kontrollerar vilka dokument som behöver vektoriseras
            for (Document document : documents.find()) {

                Object documentId = document.get("_id");
                String filename = document.getString("filename");
                String content = document.getString("content");
                String hash = document.getString("hash");

                if (!vectorSearchService.hasCurrentChunks(documentId, hash)) {

                    cacheService.invalidateCache();

                    System.out.println("Vektoriserar: " + filename);

                    int chunkCount = vectorSearchService.storeChunks(
                            documentId, filename, content, hash);

                    System.out.println("Antal sparade chunks: " + chunkCount);

                } else {
                    System.out.println("Vektorer finns redan: " + filename);
                }
            }

            // Tillfällig meny för att testa sökfunktionerna
            while (true) {

                System.out.println("\n1. Fulltextsökning");
                System.out.println("2. Vektorsökning");
                System.out.println("3. Visa sökhistorik");
                System.out.println("4. Avsluta");

                String choice = sc.nextLine();

                if (choice.equals("4")) {
                    break;
                }

                // Hämtar sökhistoriken med LRANGE och skriver ut den
                if (choice.equals("3")) {

                    System.out.println("Tidigare sökningar:");

                    for (String search : cacheService.getSearchHistory()) {
                        System.out.println(search);
                    }

                    continue;
                }

                if (!choice.equals("1") && !choice.equals("2")) {
                    System.out.println("Ogiltigt val.");
                    continue;
                }

                System.out.println("Vad vill du söka efter?");
                String query = sc.nextLine();

                if (query.isBlank()) {
                    System.out.println("Sökfrågan får inte vara tom.");
                    continue;
                }

                // Ökar sökräknaren i Redis med INCR
                long searchCount = cacheService.incrementSearchCount();
                System.out.println("Antal sökningar: " + searchCount);

                // Sparar de tio senaste sökningarna med LPUSH och LTRIM
                cacheService.addSearchHistory(query);

                // Skapar olika cachenycklar beroende på söktyp
                String cacheKey;

                if (choice.equals("1")) {
                    cacheKey = "gruppd:fulltext:" + query;
                } else {
                    cacheKey = "gruppd:vector:" + query;
                }

                // Kontrollerar om resultatet finns i Redis
                String searchResult = cacheService.get(cacheKey);

                if (searchResult != null) {

                    // Cache hit: använder det sparade sökresultatet
                    System.out.println("Resultatet från Redis (cache HIT)");

                } else {

                    // Cache miss: utför den valda sökningen
                    if (choice.equals("1")) {

                        searchResult = searchService.fullTextSearch(documents, query);

                    } else {

                        // Hämtar de fem bästa träffarna från vektorsökningen
                        List<VectorSearchService.SearchHit> hits =
                                vectorSearchService.search(query, 5);

                        StringBuilder result = new StringBuilder();

                        for (VectorSearchService.SearchHit hit : hits) {

                            result.append("Fil: ")
                                    .append(hit.filename()).append("\n");

                            result.append("Chunk: ")
                                    .append(hit.chunkIndex()).append("\n");

                            result.append("Likhetspoäng: ")
                                    .append(hit.score()).append("\n");

                            result.append(hit.text()).append("\n\n");
                        }

                        searchResult = result.toString();
                    }

                    if (searchResult.isBlank()) {
                        searchResult = "Inga sökresultat hittades.";
                    }

                    // Sparar sökresultatet i Redis med TTL
                    cacheService.save(cacheKey, searchResult);

                    System.out.println("Resultatet från MongoDB (cache MISS)");
                }

                System.out.println(searchResult);
            }

        } catch (Exception e) {
            System.out.println("Ett fel uppstod: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
