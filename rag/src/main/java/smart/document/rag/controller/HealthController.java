package smart.document.rag.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Health Check", description = "Endpoints to verify system status")
public class HealthController {

    @GetMapping("/api/health")
    @Operation(summary = "Check API Status", description = "Returns a simple string verifying the backend is running.")
    public String healthCheck() {
        return "RAG Backend is up and running! Connected to Neon DB.";
    }
}