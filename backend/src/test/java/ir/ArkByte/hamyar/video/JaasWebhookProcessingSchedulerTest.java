package ir.ArkByte.hamyar.video;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;
import ir.ArkByte.hamyar.video.repository.JaasWebhookEventRepository;
import ir.ArkByte.hamyar.video.service.JaasWebhookClaimService;
import ir.ArkByte.hamyar.video.service.JaasWebhookEventProcessor;
import ir.ArkByte.hamyar.video.service.JaasWebhookProcessingScheduler;

/** Poll loop of the inbox: recovery first, one claim per event, and failures isolated. */
@ExtendWith(MockitoExtension.class)
class JaasWebhookProcessingSchedulerTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final int BATCH_SIZE = 50;

    @Mock private JaasWebhookEventRepository repository;
    @Mock private JaasWebhookClaimService claimService;
    @Mock private JaasWebhookEventProcessor processor;
    @Mock private JaasProperties properties;

    private JaasWebhookProcessingScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new JaasWebhookProcessingScheduler(repository, claimService, processor,
                properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("every due event is claimed and processed, after the abandoned claims are recovered")
    void dueEventsAreProcessed() {
        when(properties.getWebhookProcessingBatchSize()).thenReturn(BATCH_SIZE);
        when(repository.findDueIds(JaasWebhookEventStatus.PENDING, NOW,
                PageRequest.of(0, BATCH_SIZE))).thenReturn(List.of(1L, 2L));
        when(claimService.claim(1L)).thenReturn(Optional.of("token-1"));
        when(claimService.claim(2L)).thenReturn(Optional.of("token-2"));

        scheduler.processPendingEvents();

        verify(claimService).recoverAbandoned();
        verify(processor).process(1L, "token-1");
        verify(processor).process(2L, "token-2");
        verify(claimService, never()).recordFailure(any(), any());
    }

    @Test
    @DisplayName("an event that another worker owns is skipped without a processing attempt")
    void claimedEventIsSkipped() {
        when(properties.getWebhookProcessingBatchSize()).thenReturn(BATCH_SIZE);
        when(repository.findDueIds(JaasWebhookEventStatus.PENDING, NOW,
                PageRequest.of(0, BATCH_SIZE))).thenReturn(List.of(7L));
        when(claimService.claim(7L)).thenReturn(Optional.empty());

        scheduler.processPendingEvents();

        verify(processor, never()).process(any(), any());
        verify(claimService, never()).recordFailure(any(), any());
    }

    @Test
    @DisplayName("a failing event is recorded and the rest of the batch still runs")
    void failureDoesNotStopTheBatch() {
        when(properties.getWebhookProcessingBatchSize()).thenReturn(BATCH_SIZE);
        when(repository.findDueIds(JaasWebhookEventStatus.PENDING, NOW,
                PageRequest.of(0, BATCH_SIZE))).thenReturn(List.of(1L, 2L));
        when(claimService.claim(1L)).thenReturn(Optional.of("token-1"));
        when(claimService.claim(2L)).thenReturn(Optional.of("token-2"));
        doThrow(new IllegalStateException("handler down")).when(processor).process(1L, "token-1");

        scheduler.processPendingEvents();

        verify(claimService).recordFailure(1L, "token-1");
        verify(processor).process(2L, "token-2");
    }

    @Test
    @DisplayName("a failure that cannot be recorded either still does not stop the batch")
    void unrecordableFailureDoesNotStopTheBatch() {
        when(properties.getWebhookProcessingBatchSize()).thenReturn(BATCH_SIZE);
        when(repository.findDueIds(JaasWebhookEventStatus.PENDING, NOW,
                PageRequest.of(0, BATCH_SIZE))).thenReturn(List.of(1L, 2L));
        when(claimService.claim(1L)).thenReturn(Optional.of("token-1"));
        when(claimService.claim(2L)).thenReturn(Optional.of("token-2"));
        doThrow(new IllegalStateException("handler down")).when(processor).process(1L, "token-1");
        doThrow(new IllegalStateException("database down")).when(claimService)
                .recordFailure(1L, "token-1");

        scheduler.processPendingEvents();

        verify(processor).process(2L, "token-2");
    }

    @Test
    @DisplayName("a recovery failure does not stop the poll")
    void recoveryFailureDoesNotStopThePoll() {
        when(properties.getWebhookProcessingBatchSize()).thenReturn(BATCH_SIZE);
        when(claimService.recoverAbandoned()).thenThrow(new IllegalStateException("database down"));
        when(repository.findDueIds(JaasWebhookEventStatus.PENDING, NOW,
                PageRequest.of(0, BATCH_SIZE))).thenReturn(List.of(3L));
        when(claimService.claim(3L)).thenReturn(Optional.of("token-3"));

        scheduler.processPendingEvents();

        verify(processor).process(eq(3L), eq("token-3"));
    }
}
