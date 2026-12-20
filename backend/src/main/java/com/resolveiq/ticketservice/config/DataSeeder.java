package com.resolveiq.ticketservice.config;

import com.resolveiq.ticketservice.entity.AppUser;
import com.resolveiq.ticketservice.entity.Role;
import com.resolveiq.ticketservice.entity.Ticket;
import com.resolveiq.ticketservice.entity.TicketPriority;
import com.resolveiq.ticketservice.entity.TicketStatus;
import com.resolveiq.ticketservice.entity.TriageStatus;
import com.resolveiq.ticketservice.repository.AppUserRepository;
import com.resolveiq.ticketservice.repository.TicketRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

@Configuration
@Profile("!prod")
public class DataSeeder {

    @Bean
    CommandLineRunner seedDemoData(
            AppUserRepository userRepository,
            TicketRepository ticketRepository,
            PasswordEncoder passwordEncoder) {
        return args -> {
            seedUser(userRepository, passwordEncoder, "admin@resolveiq.com", "admin123", Role.ADMIN);
            seedUser(userRepository, passwordEncoder, "agent@resolveiq.com", "agent123", Role.AGENT);
            seedUser(userRepository, passwordEncoder, "user@resolveiq.com", "user123", Role.USER);

            if (ticketRepository.count() == 0) {
                ticketRepository.saveAll(List.of(
                        Ticket.builder()
                                .title("Production checkout returning 500")
                                .description("Stripe webhook callback is timing out during payment confirmation.")
                                .status(TicketStatus.OPEN)
                                .priority(TicketPriority.CRITICAL)
                                .createdBy("user@resolveiq.com")
                                .triageStatus(TriageStatus.COMPLETED)
                                .aiCategory("BILLING")
                                .aiSentiment("URGENT")
                                .aiSuggestedReply("We are investigating the checkout 500 errors with top priority and will update you shortly.")
                                .build(),
                        Ticket.builder()
                                .title("SSO SAML login redirect loop")
                                .description("Enterprise users on Okta get redirected back to /login continuously.")
                                .status(TicketStatus.IN_PROGRESS)
                                .priority(TicketPriority.HIGH)
                                .assignedTo("agent@resolveiq.com")
                                .createdBy("user@resolveiq.com")
                                .triageStatus(TriageStatus.COMPLETED)
                                .aiCategory("AUTH")
                                .aiSentiment("FRUSTRATED")
                                .aiSuggestedReply("Our authentication team is reviewing your SAML assertion configuration now.")
                                .build(),
                        Ticket.builder()
                                .title("Invoice PDF export missing tax line")
                                .description("Downloaded February invoices omit the VAT breakdown column.")
                                .status(TicketStatus.OPEN)
                                .priority(TicketPriority.MEDIUM)
                                .createdBy("user@resolveiq.com")
                                .triageStatus(TriageStatus.COMPLETED)
                                .aiCategory("BILLING")
                                .aiSentiment("NEUTRAL")
                                .aiSuggestedReply("Thank you for flagging this. We are checking the invoice PDF template.")
                                .build(),
                        Ticket.builder()
                                .title("Dark mode contrast on settings page")
                                .description("Secondary labels are hard to read on the notification preferences card.")
                                .status(TicketStatus.RESOLVED)
                                .priority(TicketPriority.LOW)
                                .assignedTo("agent@resolveiq.com")
                                .createdBy("user@resolveiq.com")
                                .triageStatus(TriageStatus.COMPLETED)
                                .aiCategory("BUG")
                                .aiSentiment("CALM")
                                .aiSuggestedReply("Thanks for the UI feedback—we have queued a contrast fix for the next release.")
                                .build(),
                        Ticket.builder()
                                .title("EU-West API latency spike")
                                .description("P95 response times jumped from 120ms to 1.8s after the last deploy.")
                                .status(TicketStatus.OPEN)
                                .priority(TicketPriority.HIGH)
                                .createdBy("user@resolveiq.com")
                                .triageStatus(TriageStatus.COMPLETED)
                                .aiCategory("INFRASTRUCTURE")
                                .aiSentiment("URGENT")
                                .aiSuggestedReply("Our infrastructure team is inspecting EU-West database connection pools now.")
                                .build()
                ));
            }
        };
    }

    private void seedUser(AppUserRepository repo, PasswordEncoder encoder, String email, String rawPassword, Role role) {
        if (!repo.existsByEmail(email)) {
            repo.save(AppUser.builder()
                    .email(email)
                    .password(encoder.encode(rawPassword))
                    .role(role)
                    .build());
        }
    }
}
