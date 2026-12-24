package se.iths;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import org.bson.Document;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class VectorSearchService {

    // En sökträff: vilken fil, vilken chunk, hur lik frågan (score) och själva texten
    public record SearchHit(String filename, int chunkIndex, double score, String text) {}

    private final MongoCollection<Document> chunks;
    private final ChunkService chunkService = new ChunkService();
    private final EmbeddingService embeddingService = new EmbeddingService();

    // Skicka in databasen
    public VectorSearchService(MongoDatabase database) {
        this.chunks = database.getCollection("chunks");
    }

    // documentId = id för dokumentet (så vi vet vilka chunks som hör ihop).
    // Gamla chunks tas bort först när nya embeddings har genererats.
// Dokumentets hash sparas för att undvika onödig vektorisering.
    public int storeChunks(Object documentId, String filename,
                           String text, String hash) {

        List<String> parts = chunkService.chunk(text);

        if (parts.isEmpty()) {
            deleteChunks(documentId);
            return 0;
        }

        List<List<Double>> vectors = embeddingService.embed(parts);

        List<Document> docs = new ArrayList<>();

        for (int i = 0; i < parts.size(); i++) {
            docs.add(new Document("documentId", documentId)
                    .append("filename", filename)
                    .append("chunkIndex", i)
                    .append("text", parts.get(i))
                    .append("embedding", vectors.get(i))
                    .append("model", EmbeddingService.MODEL)
                    .append("hash", hash));
        }

        deleteChunks(documentId);
        chunks.insertMany(docs);

        return docs.size();
    }


    // Kontrollerar om dokumentet redan har aktuella chunks
    public boolean hasCurrentChunks(Object documentId, String hash) {

        return chunks.countDocuments(Filters.and(
                Filters.eq("documentId", documentId),
                Filters.eq("hash", hash),
                Filters.eq("model", EmbeddingService.MODEL)
        )) > 0;
    }


    public void deleteChunks(Object documentId) {
        chunks.deleteMany(Filters.eq("documentId", documentId));
    }

    public List<SearchHit> search(String query, int topK) {
        List<Double> queryVector = embeddingService.embedOne(query);

        List<SearchHit> hits = new ArrayList<>();
        for (Document chunk : chunks.find(Filters.eq("model", EmbeddingService.MODEL))) {
            List<Double> vector = chunk.getList("embedding", Double.class);
            double score = cosine(queryVector, vector);
            hits.add(new SearchHit(
                    chunk.getString("filename"),
                    chunk.getInteger("chunkIndex"),
                    score,
                    chunk.getString("text")));
        }

        hits.sort(Comparator.comparingDouble(SearchHit::score).reversed()); // högst score först
        return new ArrayList<>(hits.subList(0, Math.min(topK, hits.size())));
    }

    // Mäter hur lika två vektorer är: 1 = nästan identiska, 0 = inget gemensamt
    private static double cosine(List<Double> a, List<Double> b) {
        double dot = 0, normA = 0, normB = 0;
        for (int i = 0; i < a.size(); i++) {
            dot += a.get(i) * b.get(i);
            normA += a.get(i) * a.get(i);
            normB += b.get(i) * b.get(i);
        }
        if (normA == 0 || normB == 0) {
            return 0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}