package com.vendora.notification.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Second half of the outbox: hands events whose listener failed (or never ran, after a crash) to it again.
 * Two instances may retry the same event; the mail key keeps that to one mail.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EventRetryJob {

    /** Younger events may still be on their first try. */
    private static final Duration FIRST_RETRY_AFTER = Duration.ofMinutes(2);
    /** Resend forgets a mail key after 24 h; a later retry could send the mail twice. */
    private static final Duration GIVE_UP_AFTER = Duration.ofHours(24);
    private static final Duration KEEP_COMPLETED = Duration.ofDays(7);

    private final IncompleteEventPublications incomplete;
    private final CompletedEventPublications completed;
    private final ThreadPoolTaskExecutor applicationTaskExecutor;
    private final Set<UUID> reportedAsStuck = ConcurrentHashMap.newKeySet();

    @Scheduled(fixedDelayString = "${app.events.retry-delay-ms:60000}",
            initialDelayString = "${app.events.retry-initial-delay-ms:60000}")
    public void retryIncomplete() {
        if (applicationTaskExecutor.getQueueSize() > 0) {
            return; // earlier work still waits for a thread: retries would only pile up behind it
        }
        incomplete.resubmitIncompletePublications(this::shouldRetry);
    }

    private boolean shouldRetry(EventPublication publication) {
        Duration age = Duration.between(publication.getPublicationDate(), Instant.now());
        if (age.compareTo(GIVE_UP_AFTER) >= 0) {
            if (reportedAsStuck.add(publication.getIdentifier())) {
                log.error("[Events] Publication {} not handled within 24 h, no longer retried", publication.getIdentifier());
            }
            return false;
        }
        return age.compareTo(FIRST_RETRY_AFTER) >= 0;
    }

    @Scheduled(cron = "0 30 2 * * *")
    public void deleteOldCompleted() {
        completed.deletePublicationsOlderThan(KEEP_COMPLETED);
    }
}
