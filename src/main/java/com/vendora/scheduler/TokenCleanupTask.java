package com.vendora.scheduler;

import com.vendora.repositories.RefreshTokenRepository;
import com.vendora.repositories.VerificationTokenRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;


@Component
@RequiredArgsConstructor
@Slf4j
public class TokenCleanupTask {

    private final RefreshTokenRepository refreshTokenRepository;
    private final VerificationTokenRepository verificationTokenRepository;

    // Her gece 02:00'da çalışır
    @Scheduled(cron = "0 0 2 * * *")
    @Transactional
    public void cleanExpiredTokens() {
        LocalDateTime now = LocalDateTime.now();

        int refreshDeleted = refreshTokenRepository.deleteAllExpiredOrRevoked(now);
        if (refreshDeleted > 0) {
            log.info("[Token Cleanup] {} expired/revoked refresh token(s) deleted.", refreshDeleted);
        }

        int verificationDeleted = verificationTokenRepository.deleteAllExpiredOrUsed(now);
        if (verificationDeleted > 0) {
            log.info("[Token Cleanup] {} expired/used verification token(s) deleted.", verificationDeleted);
        }
    }
}
