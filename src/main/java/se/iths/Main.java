package se.iths;
// Startar programmet och hanterar användarens kommandon.

import com.mongodb.client.MongoCollection;
import org.bson.Document;
import java.util.Scanner;


public class Main {
    static void main() {
        String uri = "mongodb://localhost:27017";
        String databaseName = "GruppD";

        try (MongoConnection connection = new MongoConnection(uri, databaseName)) {
            MongoCollection<Document> documents = connection.getDocuments();

            SearchService searchService = new SearchService();

            searchService.createTextIndex(documents);
            System.out.println("Textindex är redo!");

            Scanner sc = new Scanner(System.in);
            System.out.println("Vad vill du söka efter?");
            String query = sc.nextLine();

            searchService.fullTextSearch(documents, query);







        }
    }
}
