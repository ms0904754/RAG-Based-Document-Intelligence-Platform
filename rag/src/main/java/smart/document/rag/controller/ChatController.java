package smart.document.rag.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/chat")
@CrossOrigin(origins = "http://localhost:5173") 
@Tag(name = "Chat Management", description = "Endpoints for AI conversations")
public class ChatController {

    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    // added ChatMemory to the constructor
    public ChatController(ChatClient.Builder chatClientBuilder, VectorStore vectorStore, ChatMemory chatMemory) {
        // add the MessageChatMemoryAdvisor to automatically remember past interactions
        this.chatClient = chatClientBuilder
                .defaultAdvisors(new MessageChatMemoryAdvisor(chatMemory))
                .build();
        this.vectorStore = vectorStore;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chatStream(@RequestParam("question") String question) {
        
        List<Document> similarDocs = vectorStore.similaritySearch(
                SearchRequest.query(question).withTopK(10)
        );

        String context = similarDocs.stream()
                .map(Document::getContent)
                .collect(Collectors.joining("\n\n"));

        List<Map<String, Object>> sources = similarDocs.stream()
                .map(doc -> Map.of(
                        "file", doc.getMetadata().getOrDefault("source_file", "Unknown Document"),
                        "text", doc.getContent()
                ))
                .distinct()
                .collect(Collectors.toList());

        // IMPROVED PROMPT: Explicitly ask for structured output
        String systemPrompt = "You are a professional assistant. " +
                "Answer the user's question based ONLY on the provided context. " +
                "Use clean, structured Markdown (headers, bullet points, and bold text) for your response. " +
                "If you don't know the answer, say so politely.\n\n" +
                "CONTEXT:\n" + context;

        Flux<String> aiResponseStream = chatClient.prompt()
                .system(systemPrompt)
                .user(question)
                .stream()
                .content();

        Flux<String> sourcesStream = Flux.defer(() -> {
            try {
                String jsonSources = new ObjectMapper().writeValueAsString(sources);
                return Flux.just("\n\n[[SOURCES_START]]" + jsonSources);
            } catch (Exception e) {
                return Flux.empty();
            }
        });

        return Flux.concat(aiResponseStream, sourcesStream);
    }
}