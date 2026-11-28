package ir.ArkByte.hamyar.reminder.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.reminder.api.dto.DraftReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.TextReminderRequest;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateDraftRequest;
import ir.ArkByte.hamyar.reminder.api.dto.VoiceDraftResponse;
import ir.ArkByte.hamyar.reminder.service.ReminderDraftService;
import jakarta.validation.Valid;

/**
 * Smart text and voice reminder drafts (Sprint 3: 3.2.1-3.2.6).
 *
 * <p>The audio endpoint answers {@code 503 SRV-002} while the speech-to-text client is a stub.</p>
 */
@RestController
public class ReminderDraftController {

    private final ReminderDraftService draftService;

    public ReminderDraftController(ReminderDraftService draftService) {
        this.draftService = draftService;
    }

    /** 3.2.1 (S3) - parse a text request into a persisted draft. */
    @PostMapping(path = "/requests/text", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DraftReminderResponse createFromText(@AuthenticationPrincipal HamyarPrincipal principal,
                                                @Valid @RequestBody TextReminderRequest request) {
        return draftService.createFromText(principal.id(), request);
    }

    /** 3.2.2 (S3) - speech-to-text, then the same draft. */
    @PostMapping(path = "/requests/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VoiceDraftResponse createFromAudio(@AuthenticationPrincipal HamyarPrincipal principal,
                                              @RequestPart("audio") MultipartFile audio) {
        return draftService.createFromAudio(principal.id(), audio);
    }

    /** 3.2.3 (S3) - one unconfirmed draft. */
    @GetMapping("/drafts/{id}")
    public DraftReminderResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                     @PathVariable Long id) {
        return draftService.get(principal.id(), id);
    }

    /** 3.2.4 (S3) - edit the draft before confirming. */
    @PutMapping("/drafts/{id}")
    public DraftReminderResponse update(@AuthenticationPrincipal HamyarPrincipal principal,
                                        @PathVariable Long id,
                                        @Valid @RequestBody UpdateDraftRequest request) {
        return draftService.update(principal.id(), id, request);
    }

    /** 3.2.5 (S3) - confirm; the row becomes a real reminder. */
    @PostMapping("/drafts/{id}/confirm")
    @ResponseStatus(HttpStatus.CREATED)
    public ReminderResponse confirm(@AuthenticationPrincipal HamyarPrincipal principal,
                                    @PathVariable Long id) {
        return draftService.confirm(principal.id(), id);
    }

    /** 3.2.6 (S3) - reject the draft (soft). */
    @DeleteMapping("/drafts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reject(@AuthenticationPrincipal HamyarPrincipal principal, @PathVariable Long id) {
        draftService.reject(principal.id(), id);
    }
}
