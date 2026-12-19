package com.resolveiq.ticketservice;

import com.resolveiq.ticketservice.dto.AssignTicketRequest;
import com.resolveiq.ticketservice.dto.CreateTicketRequest;
import com.resolveiq.ticketservice.dto.TicketResponse;
import com.resolveiq.ticketservice.service.TicketService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Testcontainers
class TicketIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @Autowired
    private TicketService ticketService;

    @Test
    void duplicateIdempotencyKeyReturnsSameTicket() {
        var req = new CreateTicketRequest("Checkout 500 error", "Users cannot complete payment");

        TicketResponse first = ticketService.createTicket(req, "idem-key-101");
        TicketResponse second = ticketService.createTicket(req, "idem-key-101");

        assertThat(second.id()).isEqualTo(first.id());
    }

    @Test
    void staleVersionThrowsOptimisticLockingFailure() {
        TicketResponse created = ticketService.createTicket(
                new CreateTicketRequest("Login timeout", "SSO redirect hangs"), "idem-key-102");

        // Agent A succeeds with version 0 -> version becomes 1
        ticketService.assignTicket(created.id(), new AssignTicketRequest("agentA@resolveiq.com", 0L));

        // Agent B tries with stale version 0 -> must fail
        assertThatThrownBy(() ->
                ticketService.assignTicket(created.id(), new AssignTicketRequest("agentB@resolveiq.com", 0L))
        ).isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}
