package com.syncvault.file_service.ai;

import com.syncvault.file_service.exception.RateLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-user sliding-window limit for /files/ask. Every question costs money (embedding + GPT call),
 * so this protects the OpenAI bill on top of the gateway's general rate limit.
 * In-memory, so it is per file-service instance; use Redis if file-service is scaled out.
 */
@Component
public class AskRateLimiter {

    private final int maxRequests;
    private final long windowMillis;
    private final ConcurrentHashMap<UUID, Deque<Long>> hits = new ConcurrentHashMap<>();

    public AskRateLimiter(@Value("${syncvault.ai.rag.ask-limit-per-minute:10}") int maxRequests) {
        this.maxRequests = maxRequests;
        this.windowMillis = 60_000L;
    }

    public void check(UUID userId) {
        long now = System.currentTimeMillis();
        Deque<Long> window = hits.computeIfAbsent(userId, id -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() > windowMillis) {
                window.pollFirst();
            }
            if (window.size() >= maxRequests) {
                throw new RateLimitExceededException(
                        "Too many questions. You can ask " + maxRequests + " questions per minute.");
            }
            window.addLast(now);
        }
    }
}
