package ir.ArkByte.hamyar.appointment.api;

import java.net.URI;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.appointment.api.dto.ConfirmBookingProposalRequest;
import ir.ArkByte.hamyar.appointment.api.dto.UpdateBookingProposalRequest;
import ir.ArkByte.hamyar.appointment.api.dto.VoiceBookingRequest;
import ir.ArkByte.hamyar.appointment.api.dto.VoiceBookingResponse;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Voice and text booking proposals (Sprint 3: 3.6.1-3.6.5).
 *
 * <p>The audio variant is transcribed by the configured speech-to-text client; it answers
 * {@code 503 SRV-002} when the provider is not configured, while the text variant works end to
 * end.</p>
 */
@Tag(name = "Booking Proposals", description = "The voice and text assistant that turns a request "
        + "into a confirmable booking proposal. A proposal books nothing until it is confirmed.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/voice-assistant/appointments")
public class BookingProposalController {

    private final BookingProposalService proposalService;

    public BookingProposalController(BookingProposalService proposalService) {
        this.proposalService = proposalService;
    }

    /** 3.6.1 (S3) - text variant. */
    @Operation(operationId = "createProposalFromText", summary = "Create a proposal from text",
            description = """
                    Parses a free-text booking request into a persisted `DRAFT` proposal. When the
                    intent is concrete the proposal is pre-filled with the doctor, the slot and the
                    session type; otherwise only the specialty is set and the client refines it with
                    `PUT /voice-assistant/appointments/{proposalId}`. A proposal is always created,
                    so the flow is resumable.

                    The same route also accepts `multipart/form-data` with a part named `audio`:
                    the upload is transcribed and then follows this same flow. OpenAPI keeps one
                    operation per route, so that variant is described here; it answers `503
                    SRV-002` until a speech-to-text implementation is configured, and its upload
                    limits answer `413` and `415`.

                    Any authenticated role. Nothing is booked: that needs
                    `POST /voice-assistant/appointments/{proposalId}/confirm`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The transcript and the new "
                    + "proposal."),
            @ApiResponse(responseCode = "413", description = "`VAL-003` the uploaded audio is "
                    + "larger than the configured limit (multipart variant)."),
            @ApiResponse(responseCode = "415", description = "`VAL-002` the uploaded media type "
                    + "is not supported (multipart variant)."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the request carries no "
                    + "text, or the multipart transcript is empty."),
            @ApiResponse(responseCode = "503", description = "`SRV-002` speech-to-text is not "
                    + "configured, so the multipart variant cannot transcribe.")
    })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VoiceBookingResponse createFromText(@AuthenticationPrincipal HamyarPrincipal principal,
                                               @Valid @RequestBody VoiceBookingRequest request) {
        return proposalService.createFromText(principal.id(), request);
    }

    /**
     * 3.6.1 (S3) - audio variant (multipart {@code audio}).
     *
     * <p>Described on {@link #createFromText} because OpenAPI keeps a single operation per route;
     * two documented handlers of the same path and method would overwrite each other.</p>
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VoiceBookingResponse createFromAudio(@AuthenticationPrincipal HamyarPrincipal principal,
                                                @RequestPart("audio") MultipartFile audio) {
        return proposalService.createFromAudio(principal.id(), audio);
    }

    /** 3.6.2 (S3) - view a proposal; stale drafts become EXPIRED. */
    @Operation(operationId = "getProposal", summary = "Read a booking proposal",
            description = """
                    Returns one proposal of the caller. A `DRAFT` whose slot has already started is
                    lazily marked `EXPIRED` on read, so a stale proposal can never be confirmed.

                    Any authenticated role; only the owner sees the proposal.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The proposal."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such proposal belongs "
                    + "to the caller.")
    })
    @GetMapping("/{proposalId}")
    public BookingProposalResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                       @Parameter(description = "Proposal id.", example = "9")
                                       @PathVariable Long proposalId) {
        return proposalService.get(principal.id(), proposalId);
    }

    /** 3.6.3 (S3) - refine doctor, slot and session type. */
    @Operation(operationId = "updateProposal", summary = "Refine a booking proposal",
            description = """
                    Sets the doctor, the slot and the session type of a `DRAFT` proposal. They are
                    validated together with the same rules as booking: the slot must belong to the
                    doctor, be open and in the future, and accept the requested session type.

                    Any authenticated role; only the owner can change the proposal.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated proposal."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the proposal, the doctor or "
                    + "the slot does not exist."),
            @ApiResponse(responseCode = "409", description = "`BIZ-002` the slot is already booked, "
                    + "or `BIZ-004` the proposal is no longer a draft."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the slot is not bookable "
                    + "or the session type does not fit.")
    })
    @PutMapping("/{proposalId}")
    public BookingProposalResponse update(@AuthenticationPrincipal HamyarPrincipal principal,
                                          @Parameter(description = "Proposal id.", example = "9")
                                          @PathVariable Long proposalId,
                                          @Valid @RequestBody UpdateBookingProposalRequest request) {
        return proposalService.update(principal.id(), proposalId, request);
    }

    /** 3.6.4 (S3) - confirm the proposal and book the slot. */
    @Operation(operationId = "confirmProposal", summary = "Confirm a proposal and book the slot",
            description = """
                    Re-validates the slot and books it exactly like `POST /appointments` as
                    `PENDING_PAYMENT` (with its price snapshot and `paymentExpiresAt` deadline),
                    then marks the proposal `CONFIRMED` and stores its `appointmentId`. The
                    appointment's virtual session, reminders and `APPOINTMENT_BOOKED`
                    notifications are deferred until payment confirmation. When the slot was
                    taken in the meantime the proposal stays `DRAFT`, so the user can pick
                    another slot.

                    Any authenticated role; only the owner can confirm the proposal.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The slot was booked as "
                    + "`PENDING_PAYMENT`; its URL is returned in the `Location` header.",
                    headers = @Header(name = "Location",
                            description = "URL of the new appointment, `/appointments/{id}`.")),
            @ApiResponse(responseCode = "404", description = "`RES-001` the proposal does not "
                    + "exist or has no usable slot."),
            @ApiResponse(responseCode = "409", description = "`BIZ-002` the slot was booked by "
                    + "someone else, `BIZ-003` the caller already holds an overlapping "
                    + "appointment, or `BIZ-004` the proposal is not a draft."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the slot became "
                    + "unbookable, e.g. the doctor is not verified, closed the slot or the time "
                    + "has passed.")
    })
    @PostMapping("/{proposalId}/confirm")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<BookAppointmentResponse> confirm(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PathVariable Long proposalId,
            @RequestBody(required = false) ConfirmBookingProposalRequest request) {
        BookAppointmentResponse booked = proposalService.confirm(principal.id(), proposalId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/appointments/{id}").buildAndExpand(booked.id()).toUri();
        return ResponseEntity.created(location).body(booked);
    }

    /** 3.6.5 (S3) - discard the proposal. */
    @Operation(operationId = "rejectProposal", summary = "Discard a booking proposal",
            description = """
                    Marks a draft proposal `REJECTED`. This is a state change, not a deletion: the
                    row stays for analysis and the confirmed appointment, if any, is untouched.

                    Any authenticated role; only the owner can discard the proposal.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The proposal is rejected."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such proposal belongs "
                    + "to the caller.")
    })
    @DeleteMapping("/{proposalId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reject(@AuthenticationPrincipal HamyarPrincipal principal,
                       @Parameter(description = "Proposal id.", example = "9")
                       @PathVariable Long proposalId) {
        proposalService.reject(principal.id(), proposalId);
    }
}
