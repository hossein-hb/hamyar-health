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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Smart text and voice reminder drafts (Sprint 3: 3.2.1-3.2.6).
 *
 * <p>The audio endpoint answers {@code 503 SRV-002} while the speech-to-text client is a stub.</p>
 */
@Tag(name = "Reminder Drafts", description = "Smart text and voice requests that become a "
        + "reminder only after an explicit confirmation.")
@SecurityRequirement(name = "bearerAuth")
@RestController
public class ReminderDraftController {

    private final ReminderDraftService draftService;

    public ReminderDraftController(ReminderDraftService draftService) {
        this.draftService = draftService;
    }

    /** 3.2.1 (S3) - parse a text request into a persisted draft. */
    @Operation(operationId = "createDraftFromText", summary = "Draft a reminder from text",
            description = """
                    Parses a free-text request into a persisted `DRAFT` reminder with
                    `source = AI_PARSED` and `needsConfirmation = true`, keeping the input as
                    `originalText`. Nothing is scheduled and nothing is notified until the draft is
                    confirmed through `POST /drafts/{id}/confirm`.

                    Any authenticated role.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The persisted draft."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the text yields no usable "
                    + "title or time.")
    })
    @PostMapping(path = "/requests/text", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DraftReminderResponse createFromText(@AuthenticationPrincipal HamyarPrincipal principal,
                                                @Valid @RequestBody TextReminderRequest request) {
        return draftService.createFromText(principal.id(), request);
    }

    /** 3.2.2 (S3) - speech-to-text, then the same draft. */
    @Operation(operationId = "createDraftFromAudio", summary = "Draft a reminder from audio",
            description = """
                    Transcribes the uploaded `audio` part and runs the transcript through the text
                    flow, returning both the transcript and the draft.

                    Not wired in the MVP: the speech-to-text port is a documented stub, so the call
                    answers `503 SRV-002` until an implementation is configured. The upload limits
                    (`413`, `415`) and the multipart contract are final.

                    Any authenticated role.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The transcript and the persisted "
                    + "draft."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the transcript is empty."),
            @ApiResponse(responseCode = "503", description = "`SRV-002` speech-to-text is not "
                    + "configured in this deployment.")
    })
    @PostMapping(path = "/requests/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VoiceDraftResponse createFromAudio(@AuthenticationPrincipal HamyarPrincipal principal,
                                              @RequestPart("audio") MultipartFile audio) {
        return draftService.createFromAudio(principal.id(), audio);
    }

    /** 3.2.3 (S3) - one unconfirmed draft. */
    @Operation(operationId = "getDraft", summary = "Read one reminder draft",
            description = "Returns one draft of the caller with `originalText` and "
                    + "`needsConfirmation`. Any authenticated role; a draft of another account is "
                    + "reported as not found.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The draft."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such draft belongs to "
                    + "the caller.")
    })
    @GetMapping("/drafts/{id}")
    public DraftReminderResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                     @Parameter(description = "Draft id.", example = "41")
                                     @PathVariable Long id) {
        return draftService.get(principal.id(), id);
    }

    /** 3.2.4 (S3) - edit the draft before confirming. */
    @Operation(operationId = "updateDraft", summary = "Edit a reminder draft",
            description = """
                    Corrects the title, the time or the type of a draft before it is confirmed;
                    `null` leaves a field unchanged. This is the only way to edit a draft.

                    Any authenticated role; only the owner can edit it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated draft."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such draft belongs to "
                    + "the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the draft is already "
                    + "confirmed or rejected."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` `remindAt` is in the "
                    + "past.")
    })
    @PutMapping("/drafts/{id}")
    public DraftReminderResponse update(@AuthenticationPrincipal HamyarPrincipal principal,
                                        @Parameter(description = "Draft id.", example = "41")
                                        @PathVariable Long id,
                                        @Valid @RequestBody UpdateDraftRequest request) {
        return draftService.update(principal.id(), id, request);
    }

    /** 3.2.5 (S3) - confirm; the row becomes a real reminder. */
    @Operation(operationId = "confirmDraft", summary = "Confirm a reminder draft",
            description = """
                    Turns the draft into a real reminder: `status = CONFIRMED` and `confirmedAt` is
                    set, and from then on the dispatcher may notify it. Only a draft can be
                    confirmed.

                    Any authenticated role; only the owner can confirm it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The confirmed reminder."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such draft belongs to "
                    + "the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the draft was already "
                    + "confirmed or rejected."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the draft has no time, or "
                    + "its time is no longer in the future.")
    })
    @PostMapping("/drafts/{id}/confirm")
    @ResponseStatus(HttpStatus.CREATED)
    public ReminderResponse confirm(@AuthenticationPrincipal HamyarPrincipal principal,
                                    @Parameter(description = "Draft id.", example = "41")
                                    @PathVariable Long id) {
        return draftService.confirm(principal.id(), id);
    }

    /** 3.2.6 (S3) - reject the draft (soft). */
    @Operation(operationId = "rejectDraft", summary = "Reject a reminder draft",
            description = """
                    Marks the draft `REJECTED`. This is deliberately soft: the row is kept for the
                    quality analysis of the parser, and no notification is ever sent for it.

                    Any authenticated role; only the owner can reject it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The draft is rejected."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such draft belongs to "
                    + "the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the draft was already "
                    + "confirmed or rejected.")
    })
    @DeleteMapping("/drafts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reject(@AuthenticationPrincipal HamyarPrincipal principal,
                       @Parameter(description = "Draft id.", example = "41")
                       @PathVariable Long id) {
        draftService.reject(principal.id(), id);
    }
}
