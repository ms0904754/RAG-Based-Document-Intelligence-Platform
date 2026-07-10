package smart.document.rag.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import smart.document.rag.entity.Document;
import smart.document.rag.repository.DocumentRepository;
import smart.document.rag.service.ChunkingService;
import smart.document.rag.service.PdfService;
import smart.document.rag.service.S3Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/documents")
@CrossOrigin(origins = "http://localhost:5173")
@Tag(name = "Document Management", description = "Endpoints for uploading and managing PDFs")
public class DocumentController {

    private final S3Service s3Service;
    private final DocumentRepository documentRepository;
    private final PdfService pdfService;
    private final ChunkingService chunkingService;
    private final VectorStore vectorStore; // NEW: The Spring AI Vector Store

    public DocumentController(S3Service s3Service, 
                              DocumentRepository documentRepository,
                              PdfService pdfService,
                              ChunkingService chunkingService,
                              VectorStore vectorStore) {
        this.s3Service = s3Service;
        this.documentRepository = documentRepository;
        this.pdfService = pdfService;
        this.chunkingService = chunkingService;
        this.vectorStore = vectorStore;
    }

    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    @Operation(summary = "Upload a PDF", description = "Uploads to S3, extracts text, chunks it, and creates vector embeddings.")
    public ResponseEntity<?> uploadDocument(@RequestParam("file") MultipartFile file) {
        
        if (file.isEmpty() || ! "application/pdf".equals(file.getContentType())) {
            return ResponseEntity.badRequest().body("Error: Only valid PDF files are allowed.");
        }

        try {
            //  Upload to S3 (Do this first so we have the URL for metadata)
            String s3Url = s3Service.uploadFile(file);

            // Extract and Chunk Text
            String rawText = pdfService.extractText(file);
            List<String> textChunks = chunkingService.chunktext(rawText, 500, 100);
            
            // Create AI Documents with Metadata
            List<org.springframework.ai.document.Document> aiDocuments = new ArrayList<>();
            for (String chunk : textChunks) {
                // Attach the S3 URL to every chunk so the AI knows exactly where this text came from
                org.springframework.ai.document.Document aiDoc = new org.springframework.ai.document.Document(
                        chunk,
                        Map.of("source_file", file.getOriginalFilename(), "s3_url", s3Url)
                );
                aiDocuments.add(aiDoc);
            }

            System.out.println("=== GENERATING EMBEDDINGS AND SAVING TO PGVECTOR... ===");
            vectorStore.add(aiDocuments); 
            System.out.println("=== SUCCESSFULLY SAVED " + aiDocuments.size() + " VECTORS ===");

            Document document = new Document(file.getOriginalFilename(), s3Url);
            Document savedDocument = documentRepository.save(document);
            
            return ResponseEntity.ok(savedDocument);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().body("Upload and processing failed: " + e.getMessage());
        }
    }

    @GetMapping
    @Operation(summary = "List all documents", description = "Returns a list of all uploaded documents.")
    public ResponseEntity<List<Document>> getAllDocuments() {
        return ResponseEntity.ok(documentRepository.findAll());
    }
}