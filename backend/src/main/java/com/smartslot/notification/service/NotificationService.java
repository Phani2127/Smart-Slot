package com.smartslot.notification.service;

import com.smartslot.common.dto.PageResponse;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.notification.dto.NotificationResponse;
import com.smartslot.notification.entity.Notification;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.repository.NotificationRepository;
import com.smartslot.user.entity.User;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository,
                               ApplicationEventPublisher eventPublisher,
                               Clock clock) {
        this.notificationRepository = notificationRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional
    public void notifyUser(User recipient, NotificationType type, String title, String message,
                           String referenceType, UUID referenceId) {
        if (recipient == null) {
            return;
        }
        Notification n = new Notification(recipient, type, title, message, referenceType, referenceId);
        n = notificationRepository.save(n);
        eventPublisher.publishEvent(new NotificationCreatedEvent(recipient.getId(), toResponse(n)));
        eventPublisher.publishEvent(new NotificationChannelEvent(
                recipient.getId(),
                recipient.getEmail(),
                recipient.getFullName(),
                recipient.getPhone(),
                NotificationChannelEvent.Channel.EMAIL,
                type,
                title,
                message
        ));
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> listMyNotifications(UUID userId, Pageable pageable) {
        Page<NotificationResponse> page = notificationRepository
                .findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public long countUnread(UUID userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public NotificationResponse markAsRead(UUID userId, UUID notificationId) {
        Notification n = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        if (!n.getUser().getId().equals(userId)) {
            throw new ForbiddenException("Cannot modify another user's notification");
        }
        if (!n.isRead()) {
            n.setRead(true);
            n.setReadAt(clock.instant());
            n = notificationRepository.save(n);
        }
        return toResponse(n);
    }

    @Transactional
    public int markAllRead(UUID userId) {
        return notificationRepository.markAllReadByUserId(userId, Instant.now(clock));
    }

    private NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(
                n.getId(), n.getType(), n.getTitle(), n.getMessage(),
                n.getReferenceType(), n.getReferenceId(), n.isRead(), n.getReadAt(), n.getCreatedAt()
        );
    }
}
