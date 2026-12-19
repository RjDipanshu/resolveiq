package com.resolveiq.ticketservice;

import com.resolveiq.ticketservice.dto.AiTriageResult;
import com.resolveiq.ticketservice.entity.TicketPriority;
import com.resolveiq.ticketservice.repository.TicketRepository;
import com.resolveiq.ticketservice.security.JwtService;
import com.resolveiq.ticketservice.service.AiTriageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ResolveIqEndToEndTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private AiTriageService aiTriageService;

    @Autowired
    private ObjectMapper objectMapper;

    private String userToken;
    private String agentToken;

    @BeforeEach
    void setUp() {
        userToken = jwtService.generateToken("user@resolveiq.com", "USER");
        agentToken = jwtService.generateToken("agent@resolveiq.com", "AGENT");
    }

    @Test
    void validationRejectsBlankShortTitleAndInvalidEnum() throws Exception {
        // Blank title
        mockMvc.perform(post("/api/v1/tickets")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "", "description": "Valid description"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists());

        // Short title (< 5 chars)
        mockMvc.perform(post("/api/v1/tickets")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "hi", "description": "Valid description"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists());

        // Invalid enum value
        mockMvc.perform(patch("/api/v1/tickets/1/status")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "INVALID_STATUS"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void authAndRbacEnforcedOnEndpoints() throws Exception {
        // Unauthenticated GET -> 401
        mockMvc.perform(get("/api/v1/tickets"))
                .andExpect(status().isUnauthorized());

        Long ticketId = createTicketViaApi("RBAC test ticket", "Testing role checks", "idem-rbac-1");

        // USER cannot assign -> 403
        mockMvc.perform(patch("/api/v1/tickets/{id}/assign", ticketId)
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"agentId": "agent@resolveiq.com", "expectedVersion": 0}
                                """))
                .andExpect(status().isForbidden());

        // USER cannot read audit logs -> 403
        mockMvc.perform(get("/api/v1/tickets/{id}/audit-logs", ticketId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        // AGENT can assign -> 200
        mockMvc.perform(patch("/api/v1/tickets/{id}/assign", ticketId)
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"agentId": "agent@resolveiq.com", "expectedVersion": 0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedTo").value("agent@resolveiq.com"))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void idempotencyReturnsSameTicketAndSingleDbRow() throws Exception {
        String idemKey = "e2e-idem-key-001";
        Long firstId = createTicketViaApi("Duplicate submit", "User double clicked", idemKey);
        Long secondId = createTicketViaApi("Duplicate submit", "User double clicked", idemKey);

        assertThat(secondId).isEqualTo(firstId);
        assertThat(ticketRepository.findByIdempotencyKey(idemKey)).isPresent();
    }

    @Test
    void optimisticLockingRejectsStaleVersionWith409() throws Exception {
        Long ticketId = createTicketViaApi("Concurrency test", "Two agents assign at once", "idem-lock-1");

        // First assign with expectedVersion=0 -> 200
        mockMvc.perform(patch("/api/v1/tickets/{id}/assign", ticketId)
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"agentId": "agent1@resolveiq.com", "expectedVersion": 0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));

        // Second assign with stale expectedVersion=0 -> 409
        mockMvc.perform(patch("/api/v1/tickets/{id}/assign", ticketId)
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"agentId": "agent2@resolveiq.com", "expectedVersion": 0}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Concurrent Modification Conflict"));
    }

    @Test
    void invalidStatusTransitionReturns409() throws Exception {
        Long ticketId = createTicketViaApi("State machine test", "Cannot jump OPEN to RESOLVED", "idem-state-1");

        mockMvc.perform(patch("/api/v1/tickets/{id}/status", ticketId)
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "RESOLVED"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Invalid Status Transition"));
    }

    @Test
    void resilience4jFallbackHandlesGeminiFailureGracefully() {
        AiTriageResult result = aiTriageService.analyzeTicket(
                "Payment failed outage",
                "Production checkout is down for all users"
        );

        assertThat(result).isNotNull();
        assertThat(result.category()).isEqualTo("GENERAL");
        assertThat(result.priority()).isEqualTo(TicketPriority.HIGH);
        assertThat(result.suggestedReply()).startsWith("Thank you for contacting support.");
    }

    private Long createTicketViaApi(String title, String description, String idempotencyKey) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/tickets")
                        .header("Authorization", "Bearer " + userToken)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new com.resolveiq.ticketservice.dto.CreateTicketRequest(title, description))))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
}
