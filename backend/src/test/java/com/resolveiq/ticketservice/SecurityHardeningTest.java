package com.resolveiq.ticketservice;

import com.resolveiq.ticketservice.dto.AiTriageResult;
import com.resolveiq.ticketservice.entity.AppUser;
import com.resolveiq.ticketservice.entity.Role;
import com.resolveiq.ticketservice.entity.TicketPriority;
import com.resolveiq.ticketservice.repository.AppUserRepository;
import com.resolveiq.ticketservice.security.JwtService;
import com.resolveiq.ticketservice.security.RateLimitFilter;
import com.resolveiq.ticketservice.service.AiTriageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityHardeningTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @Autowired
    private AiTriageService aiTriageService;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        rateLimitFilter.clearBuckets();
    }

    @Test
    void registeringWithAdminRoleAlwaysCreatesUser() throws Exception {
        String email = "hacker-" + UUID.randomUUID() + "@test.com";

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "Password@1", "role": "ADMIN"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andReturn();

        String token = objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
        String roleClaim = jwtService.extractAllClaims(token).get("role", String.class);
        assertThat(roleClaim).isEqualTo("USER");

        AppUser saved = userRepository.findByEmail(email).orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.USER);
    }

    @Test
    void idorBlockedBetweenUsers() throws Exception {
        String userAEmail = "usera-" + UUID.randomUUID() + "@test.com";
        String userBEmail = "userb-" + UUID.randomUUID() + "@test.com";
        String tokenA = jwtService.generateToken(userAEmail, "USER");
        String tokenB = jwtService.generateToken(userBEmail, "USER");

        MvcResult created = mockMvc.perform(post("/api/v1/tickets")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Private billing issue", "description": "User A private ticket"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        long ticketId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // User B cannot read User A's ticket -> 403
        mockMvc.perform(get("/api/v1/tickets/{id}", ticketId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // User B cannot comment on User A's ticket -> 403
        mockMvc.perform(post("/api/v1/tickets/{id}/comments", ticketId)
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message": "Unauthorized comment"}
                                """))
                .andExpect(status().isForbidden());

        // User B's list does not contain User A's ticket
        MvcResult listB = mockMvc.perform(get("/api/v1/tickets")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(listB.getResponse().getContentAsString()).doesNotContain("Private billing issue");
    }

    @Test
    void sixthRapidLoginReturns429TooManyRequests() throws Exception {
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email": "nonexistent@test.com", "password": "WrongPassword@1"}
                                    """))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "nonexistent@test.com", "password": "WrongPassword@1"}
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.title").value("Too Many Requests"));
    }

    @Test
    void fiveWrongPasswordsLockAccountWith423() throws Exception {
        String email = "lockout-" + UUID.randomUUID() + "@test.com";
        userRepository.save(AppUser.builder()
                .email(email)
                .password(passwordEncoder.encode("CorrectPass@1"))
                .role(Role.USER)
                .build());

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email": "%s", "password": "WrongPassword@1"}
                                    """.formatted(email)))
                    .andExpect(status().isUnauthorized());
        }

        // Clear rate-limit bucket so the 6th request tests account lockout (423), not 429
        rateLimitFilter.clearBuckets();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "CorrectPass@1"}
                                """.formatted(email)))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.title").value("Account Locked"));
    }

    @Test
    void aiOutputSanitizerStripsHtmlAndUrlsAndEnforcesCategoryAllowlist() throws Exception {
        var method = AiTriageService.class.getDeclaredMethod("sanitizeOutput", AiTriageResult.class);
        method.setAccessible(true);

        AiTriageResult malicious = new AiTriageResult(
                "HACKED_CATEGORY",
                TicketPriority.CRITICAL,
                "URGENT",
                "Click <a href='https://evil.com'>here</a> https://phishing.example.com now."
        );

        AiTriageResult sanitized = (AiTriageResult) method.invoke(aiTriageService, malicious);
        assertThat(sanitized.category()).isEqualTo("GENERAL");
        assertThat(sanitized.suggestedReply()).doesNotContain("<a", "</a>", "https://");
        assertThat(sanitized.suggestedReply()).isEqualTo("Click here now.");
    }
}
