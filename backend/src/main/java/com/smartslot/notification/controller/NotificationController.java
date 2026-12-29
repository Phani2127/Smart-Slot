package com.smartslot.notification.controller;

import com.smartslot.common.dto.MessageResponse;
import com.smartslot.common.dto.PageResponse;
import com.smartslot.notification.dto.NotificationResponse;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.notification.service.NotificationSseService;
import com.smartslot.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "In-app notification inbox")
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationSseService sseService;

    public NotificationController(NotificationService notificationService,
                                  NotificationSseService sseService) {
        this.notificationService = notificationService;
        this.sseService = sseService;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to real-time in-app notifications over Server-Sent Events (SSE)")
    public SseEmitter stream(@AuthenticationPrincipal UserPrincipal principal,
                             HttpServletResponse response) {
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
        response.setHeader(HttpHeaders.CONNECTION, "keep-alive");
        return sseService.subscribe(principal.getId());
    }

    @GetMapping
    @Operation(summary = "List paginated notifications for the current user")
    public PageResponse<NotificationResponse> list(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return notificationService.listMyNotifications(principal.getId(), PageRequest.of(page, Math.min(size, 100)));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Get unread notification count")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal UserPrincipal principal) {
        return Map.of("unreadCount", notificationService.countUnread(principal.getId()));
    }

    @PutMapping("/{id}/read")
    @Operation(summary = "Mark a notification as read")
    public NotificationResponse markRead(@AuthenticationPrincipal UserPrincipal principal,
                                         @PathVariable UUID id) {
        return notificationService.markAsRead(principal.getId(), id);
    }

    @PutMapping("/read-all")
    @Operation(summary = "Mark all notifications as read")
    public MessageResponse markAllRead(@AuthenticationPrincipal UserPrincipal principal) {
        int updated = notificationService.markAllRead(principal.getId());
        return new MessageResponse("Marked " + updated + " notification(s) as read");
    }
}
