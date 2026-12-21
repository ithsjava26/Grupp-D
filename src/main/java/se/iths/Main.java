package se.iths;
// Startar programmet och hanterar användarens kommandon.

import com.mongodb.MongoException;
import com.mongodb.client.MongoCollection;
import org.bson.Document;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;

public class Main {
    static void main() {
        Scanner scanner = new Scanner(System.in);

        Path inputPath = readInputPath(scanner);

        String uri = "mongodb://localhost:27017";
        String databaseName = "GruppD";

        try (MongoConnection mongoConnection = new MongoConnection(uri, databaseName)) {
            DocumentRepository documentRepository = new DocumentRepository(mongoConnection.getDatabase());
            MongoCollection<Document> documents = documentRepository.getDocuments();
            FileImportService fileImporter = new FileImportService(documentRepository);

            List<FileImportService.ImportResult> importResults = fileImporter.importPath(inputPath);
            if (importResults.isEmpty()) {
                System.out.println("Inga filer hittades.");
            } else {
                importResults.forEach(System.out::println);
            }

            SearchService searchService = new SearchService();
            searchService.createTextIndex(documents);
            System.out.println("Textindex är redo!");

            String query = readSearchQuery(scanner);

            searchService.fullTextSearch(documents, query);
        } catch (MongoException e) {
            System.out.println("Fel vid anslutning till MongoDB: " + e.getMessage());
        } catch (RuntimeException e) {
            System.out.println("Fel uppstod under körningen: " + e.getMessage());
        }
    }

    private static Path readInputPath(Scanner scanner) {
        while (true) {
            System.out.print("Ange sökväg till en fil eller katalog: ");

            String input = scanner.nextLine().trim();
            if (input.isBlank()) {
                System.out.println("Sökvägen får inte vara tom. Försök igen.");
                continue;
            }

            try {
                return Path.of(input);
            } catch (InvalidPathException _) {
                System.out.println("Ogiltig sökväg. Försök igen.");
            }
        }
    }

    private static String readSearchQuery(Scanner scanner) {
        while (true) {
            System.out.print("Vad vill du söka efter? ");

            String query = scanner.nextLine().trim();
            if (query.isBlank()) {
                System.out.println("Sökfrågan får inte vara tom. Försök igen.");
                continue;
            }

            return query;
        }
    }
}