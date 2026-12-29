package com.smartslot.staffportal.service;

import com.smartslot.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Dispatches employee portal login OTP emails to BOTH the employee (if configured)
 * and the shop owner so staff without email/phone access can still receive the code.
 */
@Service
public class StaffOtpEmailService {

    private static final Logger log = LoggerFactory.getLogger(StaffOtpEmailService.class);

    private final JavaMailSender mailSender;
    private final AppProperties properties;

    public StaffOtpEmailService(JavaMailSender mailSender, AppProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    /**
     * Returns masked recipient emails that received the OTP.
     */
    public List<String> sendOtp(String employeeName,
                                String shopName,
                                String employeeEmail,
                                String ownerEmail,
                                String otpCode,
                                int expiresInMinutes) {
        Set<String> recipients = new LinkedHashSet<>();
        if (employeeEmail != null && !employeeEmail.isBlank()) {
            recipients.add(employeeEmail.trim().toLowerCase());
        }
        if (ownerEmail != null && !ownerEmail.isBlank()) {
            recipients.add(ownerEmail.trim().toLowerCase());
        }

        String fromEmail = properties.passwordReset() != null && properties.passwordReset().fromEmail() != null
                ? properties.passwordReset().fromEmail()
                : "no-reply@smartslot.local";

        List<String> maskedList = new ArrayList<>();
        for (String to : recipients) {
            boolean isOwnerCopy = ownerEmail != null && to.equalsIgnoreCase(ownerEmail.trim())
                    && (employeeEmail == null || !to.equalsIgnoreCase(employeeEmail.trim()));
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(to);
            message.setSubject("SmartSlot Staff Login OTP — " + employeeName + " (" + shopName + ")");
            message.setText("""
                    Hi%s,

                    Your one-time login code for the %s Staff Portal at %s is:

                        %s

                    This code expires in %d minutes and can only be used once.
                    %s
                    If you did not request this code, please ignore this email.
                    """.formatted(
                    isOwnerCopy ? " " + shopName + " Owner" : " " + employeeName,
                    employeeName,
                    shopName,
                    otpCode,
                    expiresInMinutes,
                    isOwnerCopy ? "\n(Copy sent to shop owner in case the staff member cannot access email.)\n" : ""
            ));
            try {
                mailSender.send(message);
                log.debug("Staff OTP email dispatched to {}", maskEmail(to));
            } catch (MailException ex) {
                log.warn("Failed to send staff OTP email to {}: {}", maskEmail(to), ex.getMessage());
            }
            maskedList.add(maskEmail(to));
        }
        return maskedList;
    }

    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) return null;
        int at = email.indexOf('@');
        if (at <= 1) return "***" + (at >= 0 ? email.substring(at) : "");
        return email.charAt(0) + "***" + email.substring(at);
    }
}
