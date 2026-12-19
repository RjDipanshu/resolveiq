package com.resolveiq.ticketservice.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.resolveiq.ticketservice.dto.AiTriageResult;
import com.resolveiq.ticketservice.entity.TicketPriority;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
public class AiTriageService {

    private static final Logger log = LoggerFactory.getLogger(AiTriageService.class);
    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;

    public AiTriageService(
            ObjectMapper objectMapper,
            @Value("${gemini.api-key}") String apiKey,
            @Value("${gemini.model}") String model) {
        this.restClient = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com")
                .build();
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.model = model;
    }

    @Retry(name = "geminiTriage")
    @CircuitBreaker(name = "geminiTriage", fallbackMethod = "triageFallback")
    public AiTriageResult analyzeTicket(String title, String description) {
        String prompt = """
            Analyze this support ticket and return ONLY valid JSON with keys:
            "category" (BILLING, AUTH, BUG, INFRASTRUCTURE, GENERAL),
            "priority" (LOW, MEDIUM, HIGH, CRITICAL),
            "sentiment" (CALM, NEUTRAL, FRUSTRATED, URGENT),
            "suggestedReply" (a concise 2-sentence first response).
            Title: %s
            Description: %s
            """.formatted(title, description);

        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of("responseMimeType", "application/json")
        );

        String rawResponse = restClient.post()
                .uri("/v1beta/models/{model}:generateContent?key={key}", model, apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        try {
            JsonNode root = objectMapper.readTree(rawResponse);
            String jsonText = root.path("candidates").get(0)
                    .path("content").path("parts").get(0)
                    .path("text").asText();
            return objectMapper.readValue(jsonText, AiTriageResult.class);
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse Gemini triage response", e);
        }
    }

    // Rule-based fallback when Gemini times out, fails, or the Circuit Breaker is OPEN
    public AiTriageResult triageFallback(String title, String description, Throwable ex) {
        log.warn("AI triage failed ({}). Falling back to rule-based triage.", ex.getMessage());
        String combined = (title + " " + description).toLowerCase();
        TicketPriority fallbackPriority = (combined.contains("down") || combined.contains("outage") || combined.contains("payment failed"))
                ? TicketPriority.HIGH
                : TicketPriority.MEDIUM;

        return new AiTriageResult(
                "GENERAL",
                fallbackPriority,
                "NEUTRAL",
                "Thank you for contacting support. Your ticket has been logged and an agent will review it shortly."
        );
    }
}
