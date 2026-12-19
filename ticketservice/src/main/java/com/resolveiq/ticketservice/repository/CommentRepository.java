package com.resolveiq.ticketservice.repository;

import com.resolveiq.ticketservice.entity.Comment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    Page<Comment> findByTicketIdOrderByCreatedAtAsc(Long ticketId, Pageable pageable);
}
