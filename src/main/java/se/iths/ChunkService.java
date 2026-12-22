package se.iths;
// Delar upp texter i mindre textblock

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ChunkService {

    private final int chunkSize; // antal ord per chunk
    private final int overlap;   // antal ord som upprepas mellan två chunks

    public ChunkService() {
        // 250 ord ≈ 350-450 tokens, 35 ord överlapp ≈ 14 %
        this(250, 35);
    }

    public ChunkService(int chunkSize, int overlap) {
        if (overlap >= chunkSize) {
            throw new IllegalArgumentException("overlap måste vara mindre än chunkSize");
        }
        this.chunkSize = chunkSize;
        this.overlap = overlap;
    }

    public List<String> chunk(String text) {
        List<String> chunks = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return chunks;
        }

        String[] words = text.trim().split("\\s+");
        int step = chunkSize - overlap; // hur långt vi hoppar framåt varje gång

        for (int start = 0; start < words.length; start += step) {
            int end = Math.min(start + chunkSize, words.length);
            chunks.add(String.join(" ", Arrays.copyOfRange(words, start, end)));
            if (end == words.length) {
                break; // nådde slutet av texten
            }
        }
        return chunks;
    }
}