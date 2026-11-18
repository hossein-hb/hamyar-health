package ir.ArkByte.hamyar.reminder.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.integration.SpeechToTextClient;
import ir.ArkByte.hamyar.reminder.api.dto.DraftReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.TextReminderRequest;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateDraftRequest;
import ir.ArkByte.hamyar.reminder.api.dto.VoiceDraftResponse;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Smart text and voice reminder requests (Sprint 3: 3.2.1-3.2.6, FR-02).
 *
 * <p>A draft is a {@code reminders} row with {@code status=DRAFT} and {@code source=AI_PARSED}
 * (ERD D8), so it reuses the reminder table while never counting as a real reminder. The safety
 * rule of API v2 holds: the draft is persisted and returned, and only
 * {@link #confirm(Long, Long)} turns it into a reminder the scheduler will act on.</p>
 */
@Service
@Transactional(readOnly = true)
public class ReminderDraftService {

    private final ReminderRepository reminderRepository;
    private final UserRepository userRepository;
    private final ReminderMapper reminderMapper;
    private final ReminderTextParser textParser;
    private final SpeechToTextClient speechToTextClient;
    private final Clock clock;
    private final ZoneId zone;

    public ReminderDraftService(ReminderRepository reminderRepository, UserRepository userRepository,
                                ReminderMapper reminderMapper, ReminderTextParser textParser,
                                SpeechToTextClient speechToTextClient, Clock clock, ZoneId zone) {
        this.reminderRepository = reminderRepository;
        this.userRepository = userRepository;
        this.reminderMapper = reminderMapper;
        this.textParser = textParser;
        this.speechToTextClient = speechToTextClient;
        this.clock = clock;
        this.zone = zone;
    }

    /** Sprint 3: POST /requests/text - persists the parsed draft and returns it. */
    @Transactional
    public DraftReminderResponse createFromText(Long userId, TextReminderRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        Reminder draft = reminderRepository.save(newDraft(user, request.text()));
        return reminderMapper.toDraftResponse(draft, clock.instant());
    }

    /** Sprint 3: POST /requests/voice - transcript plus the persisted draft. */
    @Transactional
    public VoiceDraftResponse createFromAudio(Long userId, MultipartFile audio) {
        String transcript = speechToTextClient.transcribe(audio);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        Reminder draft = reminderRepository.save(newDraft(user, transcript));
        return reminderMapper.toVoiceDraft(transcript, draft, clock.instant());
    }

    /** Sprint 3: GET /drafts/{id} - only an unconfirmed draft can be read. */
    public DraftReminderResponse get(Long userId, Long draftId) {
        return reminderMapper.toDraftResponse(requireDraft(userId, draftId), clock.instant());
    }

    /** Sprint 3: PUT /drafts/{id} - edit before confirming. */
    @Transactional
    public DraftReminderResponse update(Long userId, Long draftId, UpdateDraftRequest request) {
        Reminder draft = requireDraft(userId, draftId);
        Instant now = clock.instant();
        if (request.remindAt() != null && !request.remindAt().isAfter(now)) {
            throw new BusinessRuleViolationException("زمان یادآور باید در آینده باشد");
        }
        reminderMapper.applyDraftUpdate(draft, request);
        return reminderMapper.toDraftResponse(reminderRepository.save(draft), now);
    }

    /**
     * Sprint 3: POST /drafts/{id}/confirm - {@code status=CONFIRMED} and {@code confirmedAt=now()};
     * the row becomes a real reminder.
     */
    @Transactional
    public ReminderResponse confirm(Long userId, Long draftId) {
        Reminder draft = requireDraft(userId, draftId);
        Instant now = clock.instant();
        if (draft.getRemindAt() == null) {
            throw new BusinessRuleViolationException("برای تایید پیش‌نویس، زمان یادآور لازم است");
        }
        if (!draft.getRemindAt().isAfter(now)) {
            throw new BusinessRuleViolationException("زمان یادآور باید در آینده باشد");
        }
        draft.setStatus(ReminderStatus.CONFIRMED);
        draft.setConfirmedAt(now);
        return reminderMapper.toResponse(reminderRepository.save(draft), now);
    }

    /** Sprint 3: DELETE /drafts/{id} - soft reject, kept for AI-quality analysis. */
    @Transactional
    public void reject(Long userId, Long draftId) {
        Reminder draft = requireDraft(userId, draftId);
        draft.setStatus(ReminderStatus.REJECTED);
        reminderRepository.save(draft);
    }

    private Reminder newDraft(User user, String text) {
        ReminderTextParser.ParsedReminder parsed = textParser.parse(text, clock.instant(), zone);
        Reminder draft = new Reminder(user, parsed.title());
        draft.setRemindAt(parsed.remindAt());
        draft.setReminderType(parsed.type());
        draft.setRepeatRule(parsed.repeatRule());
        draft.setStatus(ReminderStatus.DRAFT);
        draft.setSource(ReminderSource.AI_PARSED);
        draft.setOriginalText(text);
        return draft;
    }

    private Reminder requireDraft(Long userId, Long draftId) {
        Reminder reminder = reminderRepository.findByIdAndUserId(draftId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("پیش‌نویس یافت نشد"));
        if (reminder.getStatus() != ReminderStatus.DRAFT) {
            throw ConflictException.invalidState("این پیش‌نویس قبلاً تایید یا رد شده است");
        }
        return reminder;
    }
}
