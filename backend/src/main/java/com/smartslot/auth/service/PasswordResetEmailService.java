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
        sendResetLinkAndOtp(toEmail, rawToken, null);
    }

    public void sendResetLinkAndOtp(String toEmail, String rawToken, String otpCode) {
        String baseUrl = properties.frontendUrl() == null ? "http://localhost:5173" : properties.frontendUrl();
        String encodedToken = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
        String resetUrl = baseUrl.replaceAll("/+$", "") + "/reset-password?token=" + encodedToken;
        long ttlMinutes = properties.passwordReset() != null ? properties.passwordReset().tokenMinutes() : 30;
        String fromEmail = resolveFromEmail();

        String body;
        if (otpCode != null && !otpCode.isBlank()) {
            body = """
                    Hi,

                    We received a request to reset your SmartSlot password.

                    Your 6-digit verification code (OTP): %s

                    Or click the link below to set a new password (valid for %d minutes):

                    %s

                    If you did not request this, you can safely ignore this email.
                    """.formatted(otpCode, ttlMinutes, resetUrl);
        } else {
            body = """
                    Hi,

                    We received a request to reset your SmartSlot password.
                    Click the link below to set a new password (valid for %d minutes):

                    %s

                    If you did not request this, you can safely ignore this email.
                    """.formatted(ttlMinutes, resetUrl);
        }

        sendSafe(fromEmail, toEmail, "SmartSlot — Reset your password", body, "password reset email");
    }

    public void sendVerificationOtp(String toEmail, String fullName, String otpCode, int ttlMinutes) {
        String name = (fullName == null || fullName.isBlank()) ? "there" : fullName.trim();
        String body = """
                Hi %s,

                Welcome to SmartSlot! Please verify your email address using the 6-digit code below:

                %s

                This code expires in %d minutes. If you did not create this account, you can safely ignore this email.
                """.formatted(name, otpCode, ttlMinutes);

        sendSafe(resolveFromEmail(), toEmail, "SmartSlot — Verify your email address", body, "verification OTP email");
    }

    private String resolveFromEmail() {
        return properties.passwordReset() != null && properties.passwordReset().fromEmail() != null
                ? properties.passwordReset().fromEmail()
                : "no-reply@smartslot.local";
    }

    private void sendSafe(String fromEmail, String toEmail, String subject, String body, String label) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(toEmail);
        message.setSubject(subject);
        message.setText(body);

        try {
            mailSender.send(message);
            log.debug("Dispatched {} to {}", label, toEmail);
        } catch (MailException ex) {
            log.warn("Failed to send {} to {}: {}", label, toEmail, ex.getMessage());
        }
    }
}
