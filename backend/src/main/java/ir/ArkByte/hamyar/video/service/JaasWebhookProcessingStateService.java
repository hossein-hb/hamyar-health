package ir.ArkByte.hamyar.video.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;
import ir.ArkByte.hamyar.video.repository.JaasWebhookEventRepository;

/**
 * Processing state of the webhook events that belong to one virtual session (P2-09).
 *
 * <p>The inbox stores no binding while an event waits: {@code virtual_session_id} is written only at
 * the end of a successful attempt (constraint {@code ck_jaas_events_binding}). A queued event is
 * therefore not found by that column. It is found by the room identity that intake already stored:
 * {@code app_id}, {@code room_name} and {@code fqn}. Those three columns are written from the signed
 * body before the row is queued, so they are readable while the event is still pending.</p>
 *
 * <p>The room is attributed only when it is the exact current room of exactly this one session. The
 * decision reuses {@link JaasRoomBindingResolver}, so a report and the processing itself agree on
 * what a room means: the whole stored link must equal the link under the configured App ID, the App
 * ID must be configured, and the link must answer with this single session. A rotated room, an
 * ambiguous room, another tenant and a visit that no longer owns its room all contribute nothing, so
 * one visit's queue can never mark another visit incomplete.</p>
 *
 * <p>Two bounded queries serve one report: the events already bound to the session, and the queued
 * events of its room. None of them reads the body, and no event of the system is loaded.</p>
 */
@Service
@Transactional(readOnly = true)
public class JaasWebhookProcessingStateService {

    private final JaasWebhookEventRepository eventRepository;
    private final JaasRoomBindingResolver bindingResolver;
    private final JaasProperties properties;
    private final MeetingUrlGenerator meetingUrlGenerator;

    public JaasWebhookProcessingStateService(
            JaasWebhookEventRepository eventRepository,
            JaasRoomBindingResolver bindingResolver,
            JaasProperties properties,
            MeetingUrlGenerator meetingUrlGenerator) {
        this.eventRepository = eventRepository;
        this.bindingResolver = bindingResolver;
        this.properties = properties;
        this.meetingUrlGenerator = meetingUrlGenerator;
    }

    /**
     * The state of the events of one session.
     *
     * @param virtualSessionId the session, or {@code null} when the visit has none
     * @param meetingUrl      the stored link of the session's slot, used to find queued events
     */
    public JaasWebhookProcessingState stateOf(Long virtualSessionId, String meetingUrl) {
        if (virtualSessionId == null) {
            return JaasWebhookProcessingState.none();
        }
        String appId = properties.getAppId();
        if (appId == null || appId.isBlank()
                || !bindingResolver.isExactRoomOf(meetingUrl, virtualSessionId)) {
            // Without a confirmed room only the events that already carry this binding are counted.
            return state(virtualSessionId, null, null, null);
        }
        String room = meetingUrlGenerator.roomOf(meetingUrl);
        if (room == null) {
            return state(virtualSessionId, null, null, null);
        }
        return state(virtualSessionId, appId, room, appId + "/" + room);
    }

    /** Counts the bound events of the session and, when the room is confirmed, its queued ones. */
    private JaasWebhookProcessingState state(Long sessionId, String appId, String room, String fqn) {
        List<Object[]> rows = new ArrayList<>(eventRepository.countBoundByStatus(sessionId));
        if (appId != null) {
            rows.addAll(eventRepository.countUnboundByStatusForRoom(appId, room, fqn));
        }

        long pending = 0;
        long processing = 0;
        long retryWaiting = 0;
        long failed = 0;
        long processed = 0;
        long ignored = 0;
        for (Object[] row : rows) {
            JaasWebhookEventStatus status = (JaasWebhookEventStatus) row[0];
            int attempts = ((Number) row[1]).intValue();
            long count = ((Number) row[2]).longValue();
            switch (status) {
                case PENDING -> {
                    // A row that already spent an attempt waits for its retry, not for its first try.
                    if (attempts > 0) {
                        retryWaiting += count;
                    } else {
                        pending += count;
                    }
                }
                case PROCESSING -> processing += count;
                case PROCESSED -> processed += count;
                case FAILED -> failed += count;
                case IGNORED -> ignored += count;
            }
        }
        return new JaasWebhookProcessingState(pending, processing, retryWaiting, failed, processed,
                ignored);
    }
}
