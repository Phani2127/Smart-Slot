package com.smartslot.auth.service;

import com.smartslot.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Service
public class PasswordResetEmailService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetEmailService.class);

    private final JavaMailSender mailSender;
    private final AppProperties properties;

    public PasswordResetEmailService(JavaMailSender mailSender, AppProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    public void sendResetLink(String toEmail, String rawToken) {
        String baseUrl = properties.frontendUrl() == null ? "http://localhost:5173" : properties.frontendUrl();
        String encodedToken = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
        String resetUrl = baseUrl.replaceAll("/+$", "") + "/reset-password?token=" + encodedToken;
        long ttlMinutes = properties.passwordReset() != null ? properties.passwordReset().tokenMinutes() : 30;
        String fromEmail = properties.passwordReset() != null && properties.passwordReset().fromEmail() != null
                ? properties.passwordReset().fromEmail()
                : "no-reply@smartslot.local";

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(toEmail);
        message.setSubject("SmartSlot — Reset your password");
        message.setText("""
                Hi,

                We received a request to reset your SmartSlot password.
                Click the link below to set a new password (valid for %d minutes):

                %s

                If you did not request this, you can safely ignore this email.
                """.formatted(ttlMinutes, resetUrl));

        try {
            mailSender.send(message);
            log.debug("Password reset email dispatched to {}", toEmail);
        } catch (MailException ex) {
            log.warn("Failed to send password reset email to {}: {}", toEmail, ex.getMessage());
        }
    }
}
