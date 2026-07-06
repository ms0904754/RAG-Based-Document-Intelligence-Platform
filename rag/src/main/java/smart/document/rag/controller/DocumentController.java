package smart.document.rag.controller;

import java.util.*;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import smart.document.rag.entity.Document;
import smart.document.rag.repository.DocumentRepository;
import smart.document.rag.service.ChunkingService;
import smart.document.rag.service.PdfService;
import smart.document.rag.service.S3Service;
import org.springframework.ai.vectorstore.VectorStore;

@RestController
@RequestMapping("/api/documents")
@Tag(name = "Document Management", description = "Endpoints for uploading and managing PDFs")
public class DocumentController {
    private final S3Service s3Service;
    private final DocumentRepository documentRepository;
    private final PdfService pdfService;
    private final ChunkingService chunkingService;
    private final VectorStore vectorstore;

    public DocumentController(S3Service s3Service,
            DocumentRepository documentRepository,
            PdfService pdfService,
            ChunkingService chunkingService, VectorStore vectorstore) {
        this.s3Service = s3Service;
        this.documentRepository = documentRepository;
        this.pdfService = pdfService;
        this.chunkingService = chunkingService;
        this.vectorstore = vectorstore;

    }

    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    @Operation(summary = "Upload a PDF", description = "Uploads a document to AWS S3 and saves metadata to the database.")
    public ResponseEntity<?> uploadDocument(@RequestParam("file") MultipartFile file) {

        if (file.isEmpty() || !"application/pdf".equals(file.getContentType())) {
            return ResponseEntity.badRequest().body("Error: Only valid PDF files are allowed.");
        }
        try {
            String s3Url = s3Service.uploadFile(file);
            String rawText = pdfService.extractText(file);
            List<String> textChunks = chunkingService.chunktext(rawText, 500, 100);
            System.out.println("=== TOTAL CHUNKS GENERATED: " + textChunks.size() + " ===");

            System.out.println("=== TOTAL CHUNKS GENERATED: " + textChunks.size() + " ===");
            for (int i = 0; i < textChunks.size(); i++) {
                System.out.println("Chunk " + (i + 1) + ": " + textChunks.get(i));
                System.out.println("----------------------------------------------");
            }

            // create ai documents with metadata

            List<org.springframework.ai.document.Document> aiDocuments = new ArrayList<>();

            for (String chunk : textChunks) {
                // Attach the S3 URL to every chunk so the AI knows exactly where this text came
                // from
                org.springframework.ai.document.Document aiDoc = new org.springframework.ai.document.Document(
                        chunk,
                        Map.of("source_file", file.getOriginalFilename(), "s3_url", s3Url));
                aiDocuments.add(aiDoc);
            }

            System.out.println("=== GENERATING EMBEDDINGS AND SAVING TO PGVECTOR... ===");
            vectorstore.add(aiDocuments);
            System.out.println("=== SUCCESSFULLY SAVED " + aiDocuments.size() + " VECTORS ===");
            Document document = new Document(file.getOriginalFilename(), s3Url);
            Document savedDocument = documentRepository.save(document);

            return ResponseEntity.ok(savedDocument);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping
    @Operation(summary = "List all documents", description = "Returns a list of all uploaded documents.")
    public ResponseEntity<List<Document>> getAllDocuments() {
        return ResponseEntity.ok(documentRepository.findAll());
    }

}
