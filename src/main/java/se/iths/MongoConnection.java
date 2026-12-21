package se.iths;
// Ansluter till MongoDB

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;

public class MongoConnection implements AutoCloseable {
    private final MongoClient client;
    private final MongoDatabase database;

    public MongoConnection(String uri, String databaseName) {
        this.client = MongoClients.create(uri);
        this.database = client.getDatabase(databaseName);
    }

    public MongoDatabase getDatabase() {
        return database;
    }

    @Override
    public void close() {
        client.close();
    }
}