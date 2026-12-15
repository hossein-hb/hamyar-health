package ir.ArkByte.hamyar.assistant.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService.Candidate;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.assessment.service.AssessmentService;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse.AssistantOptionResponse;
import ir.ArkByte.hamyar.doctor.domain.Specialty;

/**
 * Database half of an assistant turn, in one transaction: find real doctors and free slots, store
 * the extracted symptoms as an assessment and open a DRAFT proposal. Kept apart from the LLM call
 * so no transaction is held while waiting for the network.
 */
@Service
public class AssistantProposalService {

    /** Real options plus the draft proposal created for the first one. */
    public record Result(BookingProposalResponse proposal, List<AssistantOptionResponse> options) {
    }

    private static final int MAX_OPTIONS = 3;

    private final BookingProposalService proposalService;
    private final AssessmentService assessmentService;
    private final Clock clock;

    public AssistantProposalService(BookingProposalService proposalService,
                                    AssessmentService assessmentService, Clock clock) {
        this.proposalService = proposalService;
        this.assessmentService = assessmentService;
        this.clock = clock;
    }

    /** Returns null when no verified doctor has a free slot in the window. */
    @Transactional
    public Result propose(Long userId, Specialty specialty, ConsultationType type, Instant from,
                          Instant to, String problem, String originalRequest, ZoneId zone) {
        Instant now = clock.instant();
        List<Candidate> found = proposalService.findCandidates(specialty, type, from, to, now, MAX_OPTIONS);
        if (found.isEmpty()) {
            return null;
        }
        AiAssessment assessment = assessmentService.recordFromAssistant(userId, problem,
                specialty.getName());
        BookingProposalResponse proposal = proposalService.createFromAssistant(userId, assessment,
                originalRequest, type, found.get(0));
        List<AssistantOptionResponse> options = found.stream().map(candidate -> new AssistantOptionResponse(
                candidate.doctor().getId(), candidate.doctor().getUser().getFullName(),
                specialty.getName(), candidate.slot().getId(), candidate.slot().getStartAt(),
                candidate.slot().getEndAt(), type,
                PersianTime.describe(candidate.slot().getStartAt(), now, zone))).toList();
        return new Result(proposal, options);
    }
}
