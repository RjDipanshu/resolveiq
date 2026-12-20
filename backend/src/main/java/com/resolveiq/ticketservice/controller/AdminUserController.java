package com.resolveiq.ticketservice.controller;

import com.resolveiq.ticketservice.entity.AppUser;
import com.resolveiq.ticketservice.entity.Role;
import com.resolveiq.ticketservice.entity.TicketAuditLog;
import com.resolveiq.ticketservice.repository.AppUserRepository;
import com.resolveiq.ticketservice.repository.TicketAuditLogRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private static final Logger log = LoggerFactory.getLogger(AdminUserController.class);
    private final AppUserRepository userRepository;
    private final TicketAuditLogRepository auditLogRepository;

    public AdminUserController(AppUserRepository userRepository, TicketAuditLogRepository auditLogRepository) {
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
    }

    public record UpdateUserRoleRequest(@NotNull(message = "Role is required") Role role) {}

    @PatchMapping("/{id}/role")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateUserRole(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserRoleRequest request,
            Authentication authentication) {
        AppUser user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        Role oldRole = user.getRole();
        user.setRole(request.role());
        userRepository.save(user);

        String adminEmail = authentication != null ? authentication.getName() : "SYSTEM";
        auditLogRepository.save(TicketAuditLog.builder()
                .ticketId(user.getId())
                .action("USER_ROLE_CHANGED")
                .oldValue(oldRole.name())
                .newValue(request.role().name())
                .performedBy(adminEmail)
                .build());

        log.info("Admin {} changed role of user {} from {} to {}", adminEmail, user.getEmail(), oldRole, request.role());
        return ResponseEntity.ok(Map.of(
                "id", user.getId(),
                "email", user.getEmail(),
                "role", user.getRole().name()
        ));
    }
}
