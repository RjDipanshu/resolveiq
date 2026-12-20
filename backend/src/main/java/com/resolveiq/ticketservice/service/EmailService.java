package com.resolveiq.ticketservice.service;

import com.resolveiq.ticketservice.event.EmailNotificationEvent;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final String frontendUrl;

    public EmailService(
            JavaMailSender mailSender,
            @Value("${app.mail.from}") String fromAddress,
            @Value("${app.mail.frontend-url}") String frontendUrl) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
        this.frontendUrl = frontendUrl;
    }

    public void sendTicketEmail(EmailNotificationEvent event) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromAddress);
            helper.setTo(event.to());
            helper.setSubject(event.subject());
            helper.setText(buildHtml(event), true);

            mailSender.send(message);
            log.info("Email sent to {} for ticket #{}", event.to(), event.ticketId());
        } catch (MessagingException ex) {
            log.error("Failed to send email to {} for ticket #{}: {}", event.to(), event.ticketId(), ex.getMessage());
            throw new RuntimeException("Email delivery failed", ex);
        }
    }

    private String buildHtml(EmailNotificationEvent event) {
        String ticketLink = frontendUrl + "/tickets/" + event.ticketId();
        return """
            <div style="font-family: Inter, Arial, sans-serif; max-width: 560px; margin: 0 auto; border: 1px solid #E2E8F0; border-radius: 8px; padding: 24px; color: #0F172A;">
              <p style="font-size: 12px; font-weight: 600; color: #64748B; text-transform: uppercase; margin: 0 0 8px 0;">
                ResolveIQ Incident Desk
              </p>
              <h2 style="font-size: 18px; margin: 0 0 12px 0;">%s</h2>
              <p style="font-size: 14px; line-height: 1.6; color: #334155; margin: 0 0 20px 0;">%s</p>
              <a href="%s" style="display: inline-block; background-color: #0F172A; color: #FFFFFF; text-decoration: none; padding: 10px 18px; border-radius: 6px; font-size: 13px; font-weight: 500;">
                View Ticket #%d
              </a>
              <hr style="border: none; border-top: 1px solid #E2E8F0; margin: 24px 0 12px 0;" />
              <p style="font-size: 11px; color: #94A3B8; margin: 0;">
                Automated notification from ResolveIQ. Please do not reply directly to this email.
              </p>
            </div>
            """.formatted(event.headline(), event.bodyText(), ticketLink, event.ticketId());
    }
}
