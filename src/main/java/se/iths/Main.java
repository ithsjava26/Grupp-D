package se.iths;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.model.Filters;

//TIP To <b>Run</b> code, press <shortcut actionId="Run"/> or
// click the <icon src="AllIcons.Actions.Execute"/> icon in the gutter.
public class Main {
    static void main() {

        String uri = "mongodb://localhost:27017";

        try (MongoClient client = MongoClients.create(uri)) {
            var database = client.getDatabase("...");
            var collection = database.getCollection("...");
        }
    }
}
