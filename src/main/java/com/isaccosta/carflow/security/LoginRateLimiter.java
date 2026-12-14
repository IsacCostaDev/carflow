package com.isaccosta.carflow.security;

import com.isaccosta.carflow.common.exception.TooManyRequestsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Proteção contra força bruta por janela deslizante de falhas consecutivas,
 * indexada por IP + e-mail (impede lockout direcionado de terceiros) e com teto
 * de chaves + expurgo periódico (impede crescimento ilimitado de memória / OOM).
 */
@Component
public class LoginRateLimiter {

    private static final int MAX_TRACKED_KEYS = 10_000;

    private final int maxFailedAttempts;
    private final Duration window;
    private final ConcurrentHashMap<String, Deque<Instant>> failuresByKey = new ConcurrentHashMap<>();

    public LoginRateLimiter(
            @Value("${security.rate-limit.login.max-failed-attempts:5}") int maxFailedAttempts,
            @Value("${security.rate-limit.login.window-seconds:60}") long windowSeconds) {
        this.maxFailedAttempts = maxFailedAttempts;
        this.window = Duration.ofSeconds(windowSeconds);
    }

    public static String key(String clientIp, String email) {
        String ip = (clientIp != null && !clientIp.isBlank()) ? clientIp.trim() : "unknown";
        String normalizedEmail = (email != null) ? email.trim().toLowerCase() : "";
        return ip + "|" + normalizedEmail;
    }

    public void checkAllowed(String key) {
        Deque<Instant> timestamps = failuresByKey.get(key);
        if (timestamps == null) {
            return;
        }
        Instant cutoff = Instant.now().minus(window);
        synchronized (timestamps) {
            pruneOld(timestamps, cutoff);
            if (timestamps.isEmpty()) {
                failuresByKey.remove(key, timestamps);
                return;
            }
            if (timestamps.size() >= maxFailedAttempts) {
                throw new TooManyRequestsException(
                        "Muitas tentativas inválidas de autenticação. Aguarde alguns instantes e tente novamente.");
            }
        }
    }

    public void recordFailure(String key) {
        if (failuresByKey.size() >= MAX_TRACKED_KEYS && !failuresByKey.containsKey(key)) {
            purgeExpired();
            if (failuresByKey.size() >= MAX_TRACKED_KEYS) {
                // Evita crescimento sem limite de memória sob ataque distribuído de e-mails aleatórios
                failuresByKey.clear();
            }
        }

        Instant now = Instant.now();
        Instant cutoff = now.minus(window);
        Deque<Instant> timestamps = failuresByKey.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            pruneOld(timestamps, cutoff);
            timestamps.addLast(now);
        }
    }

    public void recordSuccess(String key) {
        failuresByKey.remove(key);
    }

    @Scheduled(fixedDelay = 300_000)
    public void purgeExpired() {
        Instant cutoff = Instant.now().minus(window);
        failuresByKey.forEach((k, timestamps) -> {
            synchronized (timestamps) {
                pruneOld(timestamps, cutoff);
                if (timestamps.isEmpty()) {
                    failuresByKey.remove(k, timestamps);
                }
            }
        });
    }

    public void clearAll() {
        failuresByKey.clear();
    }

    private void pruneOld(Deque<Instant> timestamps, Instant cutoff) {
        while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
            timestamps.removeFirst();
        }
    }
}
