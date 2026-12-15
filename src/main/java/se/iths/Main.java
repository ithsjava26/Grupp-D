package se.iths;
// Startar programmet och hanterar användarens kommandon.

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.model.Filters;


public class Main {
    static void main() {

        String uri = "mongodb://localhost:27017";

        try (MongoClient client = MongoClients.create(uri)) {
            var database = client.getDatabase("...");
            var collection = database.getCollection("...");
        }
    }
}
