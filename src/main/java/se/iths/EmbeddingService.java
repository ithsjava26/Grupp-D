package se.iths;
// Pratar med den lokala embedding-modellen (Ollama) och gör text till vektorer.

import org.bson.Document;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

public class EmbeddingService {

    // Byt modellnamn här om gruppen väljer en annan modell
    public static final String MODEL = "bge-m3";
    private static final String URL = "http://localhost:11434/api/embed";

    private final HttpClient http = HttpClient.newHttpClient();

    // Gör flera texter till vektorer i ett enda anrop
    public List<List<Double>> embed(List<String> texts) {
        String body = new Document("model", MODEL).append("input", texts).toJson();

        HttpRequest request = HttpRequest.newBuilder(URI.create(URL))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new RuntimeException("Embedding-modellen svarade " + response.statusCode()
                        + ": " + response.body());
            }

            // Svaret ser ut så här: { "embeddings": [ [0.1, 0.2, ...], [0.3, ...] ] }
            List<List> rows = Document.parse(response.body()).getList("embeddings", List.class);

            List<List<Double>> vectors = new ArrayList<>();
            for (List row : rows) {
                List<Double> vector = new ArrayList<>();
                for (Object number : row) {
                    vector.add(((Number) number).doubleValue());
                }
                vectors.add(vector);
            }
            return vectors;

        } catch (IOException | InterruptedException e) {
            throw new RuntimeException("Kunde inte nå embedding-modellen. Körs Ollama?", e);
        }
    }

    // Gör en enda text (t.ex. en sökfråga) till en vektor
    public List<Double> embedOne(String text) {
        return embed(List.of(text)).get(0);
    }
}