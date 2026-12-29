package com.smartslot.notification.service;

import com.smartslot.notification.dto.NotificationResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registry of active Server-Sent Event (SSE) connections keyed by userId.
 * Supports multiple concurrent tabs per user, synchronizes writes per emitter,
 * sends periodic keep-alive comments so Cloudflare/Nginx/Vite never drop idle
 * streams, and prunes disconnected emitters automatically.
 */
@Service
public class NotificationSseService {

    private static final Logger log = LoggerFactory.getLogger(NotificationSseService.class);
    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L; // 30 minutes (EventSource auto-reconnects)

    private final Map<UUID, CopyOnWriteArrayList<SseEmitter>> emittersByUser = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID userId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emittersByUser.computeIfAbsent(userId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        Runnable cleanup = () -> removeEmitter(userId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        try {
            synchronized (emitter) {
                emitter.send(SseEmitter.event().name("connected").data(Map.of("status", "ok")));
            }
        } catch (IOException | IllegalStateException ex) {
            cleanup.run();
        }

        log.debug("Opened notification SSE stream for user {} (active={})",
                userId, emittersByUser.getOrDefault(userId, new CopyOnWriteArrayList<>()).size());
        return emitter;
    }

    public void pushToUser(UUID userId, NotificationResponse notification) {
        List<SseEmitter> emitters = emittersByUser.get(userId);
        if (emitters == null || emitters.isEmpty()) {
            log.debug("No active SSE stream for user {} (saved in DB, id={})", userId, notification.id());
            return;
        }
        int delivered = 0;
        for (SseEmitter emitter : emitters) {
            try {
                synchronized (emitter) {
                    emitter.send(SseEmitter.event().name("notification").data(notification));
                }
                delivered++;
            } catch (IOException | IllegalStateException ex) {
                removeEmitter(userId, emitter);
            }
        }
        log.debug("Pushed real-time notification {} to user {} ({} tab(s))",
                notification.id(), userId, delivered);
    }

    /**
     * Sends a tiny SSE comment every 20s so reverse proxies (Cloudflare Quick Tunnel,
     * Nginx, Vite) flush chunks and do not close idle event streams.
     */
    @Scheduled(fixedDelay = 20_000L, initialDelay = 20_000L)
    public void sendHeartbeats() {
        if (emittersByUser.isEmpty()) {
            return;
        }
        emittersByUser.forEach((userId, emitters) -> {
            for (SseEmitter emitter : emitters) {
                try {
                    synchronized (emitter) {
                        emitter.send(SseEmitter.event().comment("keepalive"));
                    }
                } catch (IOException | IllegalStateException ex) {
                    removeEmitter(userId, emitter);
                }
            }
        });
    }

    public void disconnectUser(UUID userId) {
        CopyOnWriteArrayList<SseEmitter> list = emittersByUser.remove(userId);
        if (list == null) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.complete();
            } catch (Exception ex) {
                // ignore already completed emitters
            }
        }
    }

    private void removeEmitter(UUID userId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = emittersByUser.get(userId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                emittersByUser.remove(userId, list);
            }
        }
    }
}
