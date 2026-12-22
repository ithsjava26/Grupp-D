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

            System.out.println("Vad vill du söka efter?");
            String query = sc.nextLine();

            // Ökar sökräknaren i Redis med INCR
            long searchCount = cacheService.incrementSearchCount();
            System.out.println("Antal sökningar: " + searchCount);

            // Sparar de tio senaste sökningarna med LPUSH och LTRIM
            cacheService.addSearchHistory(query);

            // Skapar cachenyckeln och kontrollerar om resultatet finns i Redis
            String cacheKey = "gruppd:fulltext:" + query;
            String searchResult = cacheService.get(cacheKey);

            if (searchResult != null) {
                // Cache hit: använder det sparade sökresultatet
                System.out.println("Resultatet från Redis (cache hit)");
            } else {
                // Cache miss: söker i MongoDB och sparar resultatet i Redis
                searchResult = searchService.fullTextSearch(documents, query);
                cacheService.save(cacheKey, searchResult);
                System.out.println("Resultatet från MongoDB (cache miss)");
            }

            System.out.println(searchResult);

            // Hämtar sökhistoriken med LRANGE och skriver ut den
            System.out.println("Tidigare sökningar:");

            for (String search : cacheService.getSearchHistory()) {
                System.out.println(search);
            }
        }
    }
}
