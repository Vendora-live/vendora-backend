package com.vendora.notification.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class EventRetryJobTest {

    @Mock IncompleteEventPublications incomplete;
    @Mock CompletedEventPublications completed;
    @Mock ThreadPoolTaskExecutor executor;

    private EventRetryJob job;

    @BeforeEach
    void setUp() {
        job = new EventRetryJob(incomplete, completed, executor);
    }

    private static EventPublication publishedAgo(Duration age) {
        EventPublication p = mock(EventPublication.class);
        when(p.getPublicationDate()).thenReturn(Instant.now().minus(age));
        lenient().when(p.getIdentifier()).thenReturn(UUID.randomUUID());
        return p;
    }

    @SuppressWarnings("unchecked")
    private Predicate<EventPublication> filterOfOneRun() {
        job.retryIncomplete();
        ArgumentCaptor<Predicate<EventPublication>> filter = ArgumentCaptor.forClass(Predicate.class);
        verify(incomplete, atLeastOnce()).resubmitIncompletePublications(filter.capture());
        return filter.getValue();
    }

    @Test
    void retries_events_between_two_minutes_and_a_day_old() {
        Predicate<EventPublication> filter = filterOfOneRun();

        assertFalse(filter.test(publishedAgo(Duration.ofSeconds(90))), "may still be on its first try");
        assertTrue(filter.test(publishedAgo(Duration.ofMinutes(3))));
        assertTrue(filter.test(publishedAgo(Duration.ofHours(23))));
    }

    @Test
    void gives_up_after_a_day_with_one_error_log(CapturedOutput output) {
        EventPublication stuck = publishedAgo(Duration.ofHours(25));

        assertFalse(filterOfOneRun().test(stuck));
        assertFalse(filterOfOneRun().test(stuck));

        assertEquals(1, output.getAll().split(stuck.getIdentifier().toString(), -1).length - 1);
        assertTrue(output.getAll().contains("ERROR"));
    }

    @Test
    void does_not_pile_retries_on_a_queue_that_is_still_busy() {
        when(executor.getQueueSize()).thenReturn(5);

        job.retryIncomplete();

        verify(incomplete, never()).resubmitIncompletePublications(any());
    }

    @Test
    void deletes_completed_events_after_a_week() {
        job.deleteOldCompleted();

        verify(completed).deletePublicationsOlderThan(Duration.ofDays(7));
    }
}
