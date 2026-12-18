package se.iths;
// Läser filer och kataloger

public class FileImportService {
    private final DocumentRepository documentRepository;
    private final HashService hashService;

    public FileImportService(DocumentRepository documentRepository, HashService hashService) {
        this.documentRepository = documentRepository;
        this.hashService = hashService;
    }

    public FileImportService(DocumentRepository documentRepository) {
        this(documentRepository, new HashService());
    }
}
