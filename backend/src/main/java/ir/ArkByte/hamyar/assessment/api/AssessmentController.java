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
import jakarta.validation.Valid;

/** Educational symptom assessment and referral (Sprint 4: 4.1.1-4.1.7). */
@RestController
@RequestMapping("/assessments")
public class AssessmentController {

    private final AssessmentService assessmentService;

    public AssessmentController(AssessmentService assessmentService) {
        this.assessmentService = assessmentService;
    }

    /** 4.1.1 (S4) - analyse and persist one assessment. */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AssessmentResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                     @Valid @RequestBody AssessmentRequest request) {
        return assessmentService.create(principal.id(), request);
    }

    /** 4.1.2 (S4) - audio variant; 503 SRV-002 while speech-to-text is stubbed. */
    @PostMapping(path = "/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VoiceAssessmentResponse createFromAudio(@AuthenticationPrincipal HamyarPrincipal principal,
                                                   @RequestPart("audio") MultipartFile audio) {
        return assessmentService.createFromAudio(principal.id(), audio);
    }

    /** 4.1.3 (S4) - own history, newest first. */
    @GetMapping
    public PageResponse<AssessmentResponse> history(@AuthenticationPrincipal HamyarPrincipal principal,
                                                    @PageableDefault(size = 20, sort = "createdAt",
                                                            direction = Sort.Direction.DESC)
                                                    Pageable pageable) {
        return assessmentService.history(principal.id(), pageable);
    }

    /** 4.1.4 (S4) - one own assessment. */
    @GetMapping("/{id}")
    public AssessmentResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                  @PathVariable Long id) {
        return assessmentService.get(principal.id(), id);
    }

    /** 4.1.5 (S4) - turn the suggestion into a booking proposal. */
    @PostMapping("/{id}/book")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingProposalResponse book(@AuthenticationPrincipal HamyarPrincipal principal,
                                        @PathVariable Long id,
                                        @RequestParam(required = false) ConsultationType sessionType) {
        return assessmentService.book(principal.id(), id, sessionType);
    }

    /** 4.1.6 (S4) - usefulness rating; 409 BIZ-004 when already rated. */
    @PostMapping("/{id}/feedback")
    public AssessmentResponse feedback(@AuthenticationPrincipal HamyarPrincipal principal,
                                       @PathVariable Long id,
                                       @Valid @RequestBody AssessmentFeedbackRequest request) {
        return assessmentService.feedback(principal.id(), id, request);
    }

    /** 4.1.7 (S4) - delete stored health information (NFR-02). */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HamyarPrincipal principal, @PathVariable Long id) {
        assessmentService.delete(principal.id(), id);
    }
}
