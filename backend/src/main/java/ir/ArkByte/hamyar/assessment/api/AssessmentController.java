package ir.ArkByte.hamyar.assessment.api;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentFeedbackRequest;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentRequest;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentResponse;
import ir.ArkByte.hamyar.assessment.api.dto.VoiceAssessmentResponse;
import ir.ArkByte.hamyar.assessment.service.AssessmentService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Educational symptom assessment and referral (Sprint 4: 4.1.1-4.1.7). */
@Tag(name = "Assessments", description = "Educational symptom assessment and specialty referral. "
        + "The output is guidance only and never replaces a doctor's diagnosis.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/assessments")
public class AssessmentController {

    private final AssessmentService assessmentService;

    public AssessmentController(AssessmentService assessmentService) {
        this.assessmentService = assessmentService;
    }

    /** 4.1.1 (S4) - analyse and persist one assessment. */
    @Operation(operationId = "createAssessment", summary = "Assess symptoms from text",
            description = """
                    Analyses the symptom description, stores the assessment with its suggested
                    specialty and emergency flag, and returns it with the emergency message (when
                    symptoms may be urgent), the fixed disclaimer and the next-step suggestion.
                    The analysis falls back to the rule-based analyser when the AI integration is
                    not configured, so the endpoint works in every deployment.

                    Any authenticated role. Only the caller's own history ever contains it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The persisted assessment."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the caller's account no "
                    + "longer exists.")
    })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AssessmentResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                     @Valid @RequestBody AssessmentRequest request) {
        return assessmentService.create(principal.id(), request);
    }

    /** 4.1.2 (S4) - audio variant; 503 SRV-002 while speech-to-text is stubbed. */
    @Operation(operationId = "createAssessmentFromAudio", summary = "Assess symptoms from audio",
            description = """
                    Transcribes the uploaded `audio` part and runs the transcript through the text
                    flow, returning both the transcript and the assessment.

                    Not wired in the MVP: the speech-to-text port is a documented stub, so the call
                    answers `503 SRV-002` until an implementation is configured. The upload limits
                    (`413`, `415`) and the multipart contract are final.

                    Any authenticated role.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The transcript and the persisted "
                    + "assessment."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the transcript is empty."),
            @ApiResponse(responseCode = "503", description = "`SRV-002` speech-to-text is not "
                    + "configured in this deployment.")
    })
    @PostMapping(path = "/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VoiceAssessmentResponse createFromAudio(@AuthenticationPrincipal HamyarPrincipal principal,
                                                   @RequestPart("audio") MultipartFile audio) {
        return assessmentService.createFromAudio(principal.id(), audio);
    }

    /** 4.1.3 (S4) - own history, newest first. */
    @Operation(operationId = "listAssessments", summary = "List the own assessment history",
            description = "The caller's assessments, newest first, as a page envelope. Any "
                    + "authenticated role; no other account's assessments are visible.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "One page of assessments."))
    @GetMapping
    public PageResponse<AssessmentResponse> history(@AuthenticationPrincipal HamyarPrincipal principal,
                                                    @PageableDefault(size = 20, sort = "createdAt",
                                                            direction = Sort.Direction.DESC)
                                                    Pageable pageable) {
        return assessmentService.history(principal.id(), pageable);
    }

    /** 4.1.4 (S4) - one own assessment. */
    @Operation(operationId = "getAssessment", summary = "Read one assessment",
            description = "Returns one assessment of the caller. Any authenticated role; an "
                    + "assessment of another account is reported as not found.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The assessment."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such assessment "
                    + "belongs to the caller.")
    })
    @GetMapping("/{id}")
    public AssessmentResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                  @Parameter(description = "Assessment id.", example = "77")
                                  @PathVariable Long id) {
        return assessmentService.get(principal.id(), id);
    }

    /** 4.1.5 (S4) - turn the suggestion into a booking proposal. */
    @Operation(operationId = "bookFromAssessment", summary = "Start a booking from an assessment",
            description = """
                    Creates a `DRAFT` booking proposal pre-filled with the specialty the assessment
                    suggested and linked to it, so the flow continues in the voice-assistant
                    endpoints (`/voice-assistant/appointments/{proposalId}`). No slot is booked
                    here.

                    Any authenticated role; only the owner of the assessment can use it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The new draft proposal."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such assessment "
                    + "belongs to the caller."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the assessment has no "
                    + "suggested specialty to book.")
    })
    @PostMapping("/{id}/book")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingProposalResponse book(@AuthenticationPrincipal HamyarPrincipal principal,
                                        @Parameter(description = "Assessment id.", example = "77")
                                        @PathVariable Long id,
                                        @Parameter(description = "Preferred delivery mode for the "
                                                + "proposal; omitted means undecided.",
                                                example = "VIRTUAL")
                                        @RequestParam(required = false) ConsultationType sessionType) {
        return assessmentService.book(principal.id(), id, sessionType);
    }

    /** 4.1.6 (S4) - usefulness rating; 409 BIZ-004 when already rated. */
    @Operation(operationId = "rateAssessment", summary = "Rate the usefulness of an assessment",
            description = """
                    Stores the 1-5 usefulness rating of an assessment, which feeds the product
                    KPI. Each assessment can be rated once.

                    Any authenticated role; only the owner of the assessment can rate it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The assessment with its rating."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such assessment "
                    + "belongs to the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the assessment already "
                    + "has a rating.")
    })
    @PostMapping("/{id}/feedback")
    public AssessmentResponse feedback(@AuthenticationPrincipal HamyarPrincipal principal,
                                       @Parameter(description = "Assessment id.", example = "77")
                                       @PathVariable Long id,
                                       @Valid @RequestBody AssessmentFeedbackRequest request) {
        return assessmentService.feedback(principal.id(), id, request);
    }

    /** 4.1.7 (S4) - delete stored health information (NFR-02). */
    @Operation(operationId = "deleteAssessment", summary = "Delete an assessment",
            description = """
                    Deletes stored health information (NFR-02). Appointments that referenced the
                    assessment keep their row with the link cleared, and the derived booking
                    proposal stays valid.

                    Any authenticated role; only the owner of the assessment can delete it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The assessment is gone."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such assessment "
                    + "belongs to the caller.")
    })
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HamyarPrincipal principal,
                       @Parameter(description = "Assessment id.", example = "77")
                       @PathVariable Long id) {
        assessmentService.delete(principal.id(), id);
    }
}
