package se.iths;
// Sparar och hämtar dokument från MongoDB

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.ReplaceOptions;
import org.bson.Document;

import java.util.Objects;

import static com.mongodb.client.model.Filters.eq;

public class DocumentRepository {
    private final MongoCollection<Document> documentCollection;

    public DocumentRepository(MongoDatabase database) {
        Objects.requireNonNull(database);
        this.documentCollection = database.getCollection("documents");
        this.documentCollection.createIndex(
                Indexes.ascending("path"),
                new IndexOptions().unique(true)
        );
        this.documentCollection.createIndex(
                Indexes.ascending("hash")
        );
    }

    public MongoCollection<Document> getDocuments() {
        return documentCollection;
    }

    public Document findByPath(String path) {
        return documentCollection.find(eq("path", path)).first();
    }

    public Document findByHash(String hash) {
        return documentCollection.find(eq("hash", hash)).first();
    }

    public void save(Document document) {
        String path = document.getString("path");
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Dokumentets sökväg får inte vara tom");
        }

        documentCollection.replaceOne(
                eq("path", path),
                document,
                new ReplaceOptions().upsert(true)
        );
    }
}