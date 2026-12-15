package se.iths;
// Startar programmet och hanterar användarens kommandon.

import com.mongodb.client.MongoCollection;
import org.bson.Document;


public class Main {
    static void main() {
        String uri = "mongodb://localhost:27017";
        String databaseName = "GruppD";

        try (MongoConnection connection = new MongoConnection(uri, databaseName)) {
            MongoCollection<Document> documents = connection.getDocuments();
            // använd documents
        }
    }
}
