package se.iths;
// Hanterar fulltext-och vektorsökning

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.IndexOptions;
import org.bson.Document;
import com.mongodb.client.model.Projections;

public class SearchService {

    public String fullTextSearch(MongoCollection<Document> collection, String query) {

        StringBuilder result = new StringBuilder();

       /* for (Document document : collection.find(Filters.text(query))) {
            System.out.println(document.getString("filename"));
        }
        */

        for (Document document : collection.find(Filters.text(query))
                .projection(Projections.metaTextScore("score"))
                .sort(Sorts.metaTextScore("score"))) {

            result.append(document.getString("filename")).append("\n");
            result.append(document.getDouble("score")).append("\n");

            String content = document.getString("content");
            // String snippet = content.substring(0, Math.min(200, content.length()));

            int position = content.toLowerCase().indexOf(query.toLowerCase());

            if (position == -1) {
                position = 0;
            }

            int start = Math.max(0, position - 100);
            int end = Math.min(content.length(), position + query.length() + 100);

            String snippet = content.substring(start, end);

            result.append(snippet).append("\n\n");
        }

        return result.toString();
    }




    public void createTextIndex(MongoCollection<Document> collection) {
        collection.createIndex(
                Indexes.text("content"),
                new IndexOptions().defaultLanguage("swedish")
        );
    }
}
