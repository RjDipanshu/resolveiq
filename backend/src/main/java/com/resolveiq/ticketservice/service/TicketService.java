package com.resolveiq.ticketservice.service;

import com.resolveiq.ticketservice.dto.AssignTicketRequest;
import com.resolveiq.ticketservice.dto.CommentResponse;
import com.resolveiq.ticketservice.dto.CreateCommentRequest;
import com.resolveiq.ticketservice.dto.CreateTicketRequest;
import com.resolveiq.ticketservice.dto.TicketResponse;
import com.resolveiq.ticketservice.entity.Comment;
import com.resolveiq.ticketservice.entity.OutboxEvent;
import com.resolveiq.ticketservice.entity.Ticket;
import com.resolveiq.ticketservice.entity.TicketAuditLog;
import com.resolveiq.ticketservice.entity.TicketPriority;
import com.resolveiq.ticketservice.entity.TicketStatus;
import com.resolveiq.ticketservice.event.EmailNotificationEvent;
import com.resolveiq.ticketservice.event.TicketCreatedEvent;
import com.resolveiq.ticketservice.exception.InvalidStatusTransitionException;
import com.resolveiq.ticketservice.exception.TicketNotFoundException;
import com.resolveiq.ticketservice.repository.CommentRepository;
import com.resolveiq.ticketservice.repository.OutboxEventRepository;
import com.resolveiq.ticketservice.repository.TicketAuditLogRepository;
import com.resolveiq.ticketservice.repository.TicketRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import java.util.List;

@Service
public class TicketService {

    private final TicketRepository ticketRepository;
    private final CommentRepository commentRepository;
    private final TicketAuditLogRepository auditLogRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    // Constructor Injection (Best Practice over @Autowired on fields)
    public TicketService(
            TicketRepository ticketRepository,
            CommentRepository commentRepository,
            TicketAuditLogRepository auditLogRepository,
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper) {
        this.ticketRepository = ticketRepository;
        this.commentRepository = commentRepository;
        this.auditLogRepository = auditLogRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public TicketResponse createTicket(CreateTicketRequest request, String idempotencyKey) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = ticketRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                return mapToResponse(existing.get());
            }
        }

        String currentUserEmail = getCurrentUsername();
        Ticket ticket = Ticket.builder()
                .title(request.title())
                .description(request.description())
                .idempotencyKey(idempotencyKey)
                .createdBy(currentUserEmail)
                .build();

        try {
            Ticket saved = ticketRepository.saveAndFlush(ticket);
            recordAudit(saved.getId(), "CREATED", null, saved.getStatus().name(), currentUserEmail);
            String payload = objectMapper.writeValueAsString(
                    new TicketCreatedEvent(saved.getId(), saved.getTitle(), saved.getDescription())
            );
            outboxEventRepository.save(OutboxEvent.builder()
                    .eventType("TICKET_CREATED")
                    .payload(payload)
                    .status("PENDING")
                    .build());
            queueEmail(
                    saved.getCreatedBy(),
                    "[ResolveIQ #" + saved.getId() + "] Ticket Received: " + saved.getTitle(),
                    "We received your incident report",
                    "Your ticket has been logged with priority " + saved.getPriority() + ". Our team is reviewing it.",
                    saved.getId()
            );
            return mapToResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Handles two identical requests hitting the DB at the exact same millisecond
            if (idempotencyKey != null && !idempotencyKey.isBlank()) {
                return ticketRepository.findByIdempotencyKey(idempotencyKey)
                        .map(this::mapToResponse)
                        .orElseThrow(() -> ex);
            }
            throw ex;
        }
    }

    public Page<TicketResponse> getAllTickets(TicketStatus status, TicketPriority priority, Pageable pageable) {
        if (isStaffUser()) {
            return ticketRepository.findAllWithFilters(status, priority, pageable)
                    .map(this::mapToResponse);
        }
        return ticketRepository.findByCreatedByWithFilters(status, priority, getCurrentUsername(), pageable)
                .map(this::mapToResponse);
    }

    public TicketResponse getTicketById(Long id) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new TicketNotFoundException(id));
        assertCanAccessTicket(ticket);
        return mapToResponse(ticket);
    }

    @Transactional
    public TicketResponse updateTicketStatus(Long id, TicketStatus newStatus) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new TicketNotFoundException(id));

        if (!ticket.getStatus().canTransitionTo(newStatus)) {
            throw new InvalidStatusTransitionException(ticket.getStatus(), newStatus);
        }

        TicketStatus previousStatus = ticket.getStatus();
        ticket.setStatus(newStatus);
        Ticket saved = ticketRepository.saveAndFlush(ticket);
        recordAudit(saved.getId(), "STATUS_CHANGED", previousStatus.name(), newStatus.name(), getCurrentUsername());
        return mapToResponse(saved);
    }

    @Transactional
    public TicketResponse assignTicket(Long id, AssignTicketRequest request) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new TicketNotFoundException(id));

        if (!request.expectedVersion().equals(ticket.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(Ticket.class, id);
        }

        String previousAgent = ticket.getAssignedTo();
        ticket.setAssignedTo(request.agentId());

        Ticket saved = ticketRepository.saveAndFlush(ticket);
        recordAudit(saved.getId(), "ASSIGNED", previousAgent, request.agentId(), getCurrentUsername());
        queueEmail(
                saved.getAssignedTo(),
                "[ResolveIQ #" + saved.getId() + "] Assigned to You: " + saved.getTitle(),
                "New ticket assigned to you",
                "Priority: " + saved.getPriority() + " | SLA Due: " + saved.getSlaDueAt(),
                saved.getId()
        );
        return mapToResponse(saved);
    }

    @Transactional
    public CommentResponse addComment(Long ticketId, CreateCommentRequest request) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new TicketNotFoundException(ticketId));
        assertCanAccessTicket(ticket);

        Comment comment = Comment.builder()
                .message(request.message())
                .ticket(ticket)
                .build();

        Comment saved = commentRepository.save(comment);
        queueEmail(
                ticket.getCreatedBy(),
                "[ResolveIQ #" + ticket.getId() + "] New Reply on Your Ticket",
                "An agent replied to your ticket",
                request.message(),
                ticket.getId()
        );
        return new CommentResponse(saved.getId(), ticketId, saved.getMessage(), saved.getCreatedAt());
    }

    public Page<CommentResponse> getComments(Long ticketId, Pageable pageable) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new TicketNotFoundException(ticketId));
        assertCanAccessTicket(ticket);
        return commentRepository.findByTicketIdOrderByCreatedAtAsc(ticketId, pageable)
                .map(c -> new CommentResponse(c.getId(), ticketId, c.getMessage(), c.getCreatedAt()));
    }

    public List<TicketAuditLog> getAuditLogs(Long ticketId) {
        if (!ticketRepository.existsById(ticketId)) {
            throw new TicketNotFoundException(ticketId);
        }
        return auditLogRepository.findByTicketIdOrderByCreatedAtDesc(ticketId);
    }

    private void queueEmail(String to, String subject, String headline, String bodyText, Long ticketId) {
        try {
            String payload = objectMapper.writeValueAsString(
                    new EmailNotificationEvent(to, subject, headline, bodyText, ticketId)
            );
            outboxEventRepository.save(OutboxEvent.builder()
                    .eventType("SEND_EMAIL")
                    .payload(payload)
                    .status("PENDING")
                    .build());
        } catch (Exception ex) {
            throw new RuntimeException("Failed to serialize email event", ex);
        }
    }

    private void assertCanAccessTicket(Ticket ticket) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return;
        }
        if (isStaffUser()) {
            return;
        }
        if (!auth.getName().equalsIgnoreCase(ticket.getCreatedBy())) {
            throw new AccessDeniedException("You do not have permission to access this ticket.");
        }
    }

    private boolean isStaffUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return true;
        }
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_AGENT".equals(a.getAuthority()) || "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private String getCurrentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
            return auth.getName();
        }
        return "SYSTEM";
    }

    private void recordAudit(Long ticketId, String action, String oldValue, String newValue, String performedBy) {
        auditLogRepository.save(TicketAuditLog.builder()
                .ticketId(ticketId)
                .action(action)
                .oldValue(oldValue)
                .newValue(newValue)
                .performedBy(performedBy)
                .build());
    }

    private TicketResponse mapToResponse(Ticket ticket) {
        return new TicketResponse(
                ticket.getId(),
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getStatus(),
                ticket.getPriority(),
                ticket.getAssignedTo(),
                ticket.getVersion(),
                ticket.getTriageStatus(),
                ticket.getAiCategory(),
                ticket.getAiSentiment(),
                ticket.getAiSuggestedReply(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt()
        );
    }
}
