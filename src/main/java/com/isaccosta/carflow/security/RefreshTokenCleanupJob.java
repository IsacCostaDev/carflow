package com.isaccosta.carflow.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Expurga periodicamente refresh tokens expirados ou revogados há mais de 30 dias,
 * mantendo a tabela refresh_tokens enxuta em produção.
 */
@Component
public class RefreshTokenCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenCleanupJob.class);

    private final RefreshTokenRepository refreshTokenRepository;

    public RefreshTokenCleanupJob(RefreshTokenRepository refreshTokenRepository) {
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void purgeExpiredTokens() {
        Instant now = Instant.now();
        Instant revokedCutoff = now.minus(30, ChronoUnit.DAYS);
        int deleted = refreshTokenRepository.deleteExpiredOrOldRevoked(now, revokedCutoff);
        if (deleted > 0) {
            log.info("RefreshTokenCleanupJob removeu {} tokens expirados/revogados antigos.", deleted);
        }
    }
}
