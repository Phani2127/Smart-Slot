package com.smartslot.notification.service;

import com.smartslot.notification.entity.NotificationType;

public record NotificationEmailEvent(
        String recipientEmail,
        String recipientName,
        NotificationType type,
        String title,
        String message
) {
}
