package com.isaccosta.carflow.security;

import com.isaccosta.carflow.common.exception.TooManyRequestsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Proteção leve contra força bruta no /auth/login por janela deslizante de falhas
 * consecutivas para o mesmo e-mail. Limpa o histórico em caso de login bem-sucedido.
 */
@Component
public class LoginRateLimiter {

    private final int maxFailedAttempts;
    private final Duration window;
    private final ConcurrentHashMap<String, Deque<Instant>> failuresByKey = new ConcurrentHashMap<>();

    public LoginRateLimiter(
            @Value("${security.rate-limit.login.max-failed-attempts:5}") int maxFailedAttempts,
            @Value("${security.rate-limit.login.window-seconds:60}") long windowSeconds) {
        this.maxFailedAttempts = maxFailedAttempts;
        this.window = Duration.ofSeconds(windowSeconds);
    }

    public void checkAllowed(String key) {
        Deque<Instant> timestamps = failuresByKey.get(key);
        if (timestamps == null) {
            return;
        }
        Instant cutoff = Instant.now().minus(window);
        synchronized (timestamps) {
            pruneOld(timestamps, cutoff);
            if (timestamps.size() >= maxFailedAttempts) {
                throw new TooManyRequestsException(
                        "Muitas tentativas inválidas de login. Aguarde alguns instantes e tente novamente.");
            }
        }
    }

    public void recordFailure(String key) {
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

    public void clearAll() {
        failuresByKey.clear();
    }

    private void pruneOld(Deque<Instant> timestamps, Instant cutoff) {
        while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
            timestamps.removeFirst();
        }
    }
}
