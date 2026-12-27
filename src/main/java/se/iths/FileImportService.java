package se.iths;
// Läser filer och kataloger

import org.bson.Document;
import org.bson.types.ObjectId;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

public class FileImportService {
    private static final Set<String> SUPPORTED_FILE_EXTENSIONS = Set.of(".txt", ".md");
    // Konstant som håller BSON-dokument under MongoDB:s gräns på 16 MiB med utrymme för metadata
    private static final long MAX_FILE_BYTES = 15L * 1024 * 1024;

    private final DocumentRepository documentRepository;
    private final HashService hashService;

    public FileImportService(DocumentRepository documentRepository, HashService hashService) {
        this.documentRepository = documentRepository;
        this.hashService = hashService;
    }

    public FileImportService(DocumentRepository documentRepository) {
        this(documentRepository, new HashService());
    }

    public List<ImportResult> importPath(Path input) {
        if (input == null) {
            return List.of(new ImportResult("(ingen sökväg)", Status.FAILED,
                    "Ingen sökväg angavs."));
        }

        List<ImportResult> results = new ArrayList<>();

        try {
            Path path = input.toAbsolutePath().normalize();

            if (!Files.exists(path)) {
                return List.of(new ImportResult(path.toString(), Status.FAILED,
                        "Sökvägen finns inte eller kan inte nås."));
            }
            if (!Files.isReadable(path)) {
                return List.of(new ImportResult(path.toString(), Status.FAILED,
                        "Sökvägen är inte läsbar."));
            }

            if (Files.isRegularFile(path)) {
                results.add(importFile(path));
            } else if (Files.isDirectory(path)) {
                importFilesFromDirectory(path, results);
            } else {
                results.add(new ImportResult(path.toString(), Status.FAILED,
                        "Sökvägen är varken en vanlig fil eller en katalog."));
            }
        } catch (Exception e) {
            results.add(new ImportResult(input.toString(), Status.FAILED,
                    "Ett oväntat fel uppstod: " + e.getMessage()));
        }
        return List.copyOf(results);
    }

    private void importFilesFromDirectory(Path path, List<ImportResult> results) {
        try (Stream<Path> files = Files.walk(path)) {
            files.filter(Files::isRegularFile) // behåller bara vanliga filer och hoppar över katalogerna
                    .sorted()
                    .forEach(file -> results.add(importFile(file)));
        } catch (Exception e) {
            results.add(new ImportResult(path.toString(), Status.FAILED,
                    "Kunde inte läsa hela katalogen: " + e.getMessage()));
        }
    }

    private ImportResult importFile(Path file) {
        String displayPath = file.toString();
        String fileExtension = getExtension(file);

        if (!SUPPORTED_FILE_EXTENSIONS.contains(fileExtension)) {
            return new ImportResult(displayPath, Status.UNSUPPORTED,
                    "Filformatet stöds inte. Endast .txt och .md stöds.");
        }

        try {
            Path realPath = file.toRealPath();
            String canonicalPath = realPath.toString();

            if (!Files.isReadable(realPath)) {
                return new ImportResult(canonicalPath, Status.FAILED,
                        "Filen är inte läsbar");
            }

            if (Files.size(realPath) > MAX_FILE_BYTES) {
                return new ImportResult(canonicalPath, Status.FAILED,
                        "Filen är större än den tillåtna gränsen.");
            }

            byte[] bytes = Files.readAllBytes(realPath);
            if (bytes.length > MAX_FILE_BYTES) {
                return new ImportResult(canonicalPath, Status.FAILED,
                        "Filen blev större än den tillåtna gränsen under läsning.");
            }

            String content = decodeUtf8(bytes);
            if (content.isBlank()) {
                return new ImportResult(canonicalPath, Status.EMPTY,
                        "Filen är tom eller innehåller bara blanksteg. Databasen ändrades inte.");
            }

            String hash = hashService.sha256(bytes);
            Document existing = documentRepository.findByPath(canonicalPath);

            if (existing != null && hash.equals(existing.get("hash"))) {
                return new ImportResult(canonicalPath, Status.UNCHANGED,
                        "Innehållet är oförändrat. Ingen uppdatering behövdes.");
            }

            Document duplicate = documentRepository.findByHash(hash);
            if (duplicate != null && !canonicalPath.equals(duplicate.getString("path"))) {
                return new ImportResult(canonicalPath, Status.DUPLICATE,
                        "Samma innehåll finns redan i " + duplicate.getString("path")
                                + ". Filen importerades inte.");
            }

            ObjectId id;
            if (existing == null) {
                id = new ObjectId();
            } else {
                Object existingId = existing.get("_id");
                if (!(existingId instanceof ObjectId)) {
                    return new ImportResult(canonicalPath, Status.FAILED,
                            "Befintlig post har ett _id som inte är av typen ObjectId.");
                }
                id = (ObjectId) existingId;
            }

            Document mongoDocument = new Document("_id", id)
                    .append("filename", realPath.getFileName().toString())
                    .append("path", canonicalPath)
                    .append("content", content)
                    .append("hash", hash)
                    .append("timestamp", Instant.now());

            documentRepository.save(mongoDocument);

            if (existing == null) {
                return new ImportResult(canonicalPath, Status.IMPORTED,
                        "Filen importerades.");
            } else {
                return new ImportResult(canonicalPath, Status.UPDATED,
                        "Filen hade ändrats och dokumentet uppdaterades.");
            }
        } catch (IOException e) {
            return new ImportResult(displayPath, Status.FAILED,
                    "Import av filen misslyckades: " + e.getMessage());
        }
    }

    private String decodeUtf8(byte[] bytes) throws IOException {
        return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString();
    }

    private String getExtension(Path path) {
        Path fileNamePath = path.getFileName();
        if (fileNamePath == null) {
            return "";
        }

        String fileName = fileNamePath.toString();
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex < 0 ? "" : fileName.substring(dotIndex).toLowerCase(Locale.ROOT);
    }

    public enum Status {
        IMPORTED,
        UPDATED,
        UNCHANGED,
        DUPLICATE,
        EMPTY,
        UNSUPPORTED,
        FAILED
    }

    public record ImportResult(String path, Status status, String message) {
        @Override
        public String toString() {
            return status + " | " + path + " | " + message;
        }
    }
}