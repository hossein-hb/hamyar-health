package ir.ArkByte.hamyar.assessment.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentFeedbackRequest;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentRequest;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentResponse;
import ir.ArkByte.hamyar.assessment.api.dto.VoiceAssessmentResponse;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.assessment.domain.AssessmentEngine;
import ir.ArkByte.hamyar.assessment.mapper.AssessmentMapper;
import ir.ArkByte.hamyar.assessment.repository.AiAssessmentRepository;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.integration.SpeechToTextClient;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.service.SpecialtyResolver;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Educational symptom assessment and referral (Sprint 4: 4.1.1-4.1.7; FR-05, NFR-03).
 *
 * <p>Every response carries the non-diagnostic disclaimer, and the emergency flag comes from the
 * rule-based warning-sign check rather than from a model, so the safety message cannot be disabled
 * by an unavailable integration. The engine is recorded as {@code RULE_BASED} (ERD D33).</p>
 */
@Service
@Transactional(readOnly = true)
public class AssessmentService {

    private static final Logger log = LoggerFactory.getLogger(AssessmentService.class);

    private final AiAssessmentRepository assessmentRepository;
    private final UserRepository userRepository;
    private final SpecialtyResolver specialtyResolver;
    private final AssessmentMapper assessmentMapper;
    private final SymptomAnalyzer symptomAnalyzer;
    private final SpeechToTextClient speechToTextClient;
    private final BookingProposalService bookingProposalService;
    private final AuditService auditService;

    public AssessmentService(AiAssessmentRepository assessmentRepository,
                             UserRepository userRepository,
                             SpecialtyResolver specialtyResolver,
                             AssessmentMapper assessmentMapper,
                             SymptomAnalyzer symptomAnalyzer,
                             SpeechToTextClient speechToTextClient,
                             BookingProposalService bookingProposalService,
                             AuditService auditService) {
        this.assessmentRepository = assessmentRepository;
        this.userRepository = userRepository;
        this.specialtyResolver = specialtyResolver;
        this.assessmentMapper = assessmentMapper;
        this.symptomAnalyzer = symptomAnalyzer;
        this.speechToTextClient = speechToTextClient;
        this.bookingProposalService = bookingProposalService;
        this.auditService = auditService;
    }

    /** Sprint 4: POST /assessments - analyse, persist and return the assessment. */
    @Transactional
    public AssessmentResponse create(Long userId, AssessmentRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        AiAssessment assessment = analyze(user, request);
        auditService.recordActor(userId);
        return toResponse(assessmentRepository.save(assessment));
    }

    /** Sprint 4: POST /assessments/voice - transcript plus the persisted assessment. */
    @Transactional
    public VoiceAssessmentResponse createFromAudio(Long userId, MultipartFile audio) {
        String transcript = speechToTextClient.transcribe(audio);
        if (transcript == null || transcript.isBlank()) {
            throw new BusinessRuleViolationException("متنی از فایل صوتی تشخیص داده نشد");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        AiAssessment assessment = analyze(user, new AssessmentRequest(transcript));
        auditService.recordActor(userId);
        AiAssessment saved = assessmentRepository.save(assessment);
        return assessmentMapper.toVoiceAssessment(transcript, saved,
                emergencyMessage(saved), AssessmentMessages.DISCLAIMER);
    }

    /** Sprint 4: GET /assessments - own history, newest first. */
    public PageResponse<AssessmentResponse> history(Long userId, Pageable pageable) {
        Page<AiAssessment> page = assessmentRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        return PageMapper.toPageResponse(page, this::toResponse);
    }

    /** Sprint 4: GET /assessments/{id} - owner only. */
    public AssessmentResponse get(Long userId, Long assessmentId) {
        return toResponse(requireOwn(userId, assessmentId));
    }

    /**
     * The booking assistant (B3-13) stores the complaint the user described as a rule-based
     * assessment with the suggested specialty, so the later draft proposal can link it. It is the
     * same educational, non-diagnostic record as {@link #create}; no diagnosis is produced here.
     */
    @Transactional
    public AiAssessment recordFromAssistant(Long userId, String problem, String specialtyName) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        AssessmentRequest request = new AssessmentRequest(problem);
        SymptomAnalyzer.Analysis analysis = analyzeSymptoms(problem);
        Specialty specialty = specialtyNamed(specialtyName != null ? specialtyName
                : analysis.specialtyName());
        AiAssessment assessment = assessmentMapper.toNewAssessment(request, user,
                AssessmentEngine.RULE_BASED, specialty, analysis.emergency());
        auditService.recordActor(userId);
        return assessmentRepository.save(assessment);
    }

    /**
     * Sprint 4: POST /assessments/{id}/book - turns the suggested specialty into a booking proposal
     * (4.1.5) and continues in the 3.6 flow.
     */
    @Transactional
    public BookingProposalResponse book(Long userId, Long assessmentId, ConsultationType sessionType) {
        AiAssessment assessment = requireOwn(userId, assessmentId);
        if (assessment.isEmergency()) {
            throw new BusinessRuleViolationException(
                    "برای علائم اورژانسی ابتدا با اورژانس ۱۱۵ تماس بگیرید");
        }
        return bookingProposalService.createFromAssessment(userId, assessment, sessionType);
    }

    /** Sprint 4: POST /assessments/{id}/feedback - one usefulness rating per assessment. */
    @Transactional
    public AssessmentResponse feedback(Long userId, Long assessmentId,
                                       AssessmentFeedbackRequest request) {
        AiAssessment assessment = requireOwn(userId, assessmentId);
        if (assessment.getUsefulnessRating() != null) {
            throw ConflictException.invalidState("برای این ارزیابی قبلاً بازخورد ثبت شده است");
        }
        assessment.setUsefulnessRating(request.rating().shortValue());
        return toResponse(assessmentRepository.save(assessment));
    }

    /** Sprint 4: DELETE /assessments/{id} - delete stored health information (NFR-02). */
    @Transactional
    public void delete(Long userId, Long assessmentId) {
        AiAssessment assessment = requireOwn(userId, assessmentId);
        assessmentRepository.delete(assessment);
    }

    private AiAssessment analyze(User user, AssessmentRequest request) {
        SymptomAnalyzer.Analysis analysis = analyzeSymptoms(request.text());
        Specialty specialty = specialtyNamed(analysis.specialtyName());
        AiAssessment assessment = assessmentMapper.toNewAssessment(request, user,
                AssessmentEngine.RULE_BASED, specialty, analysis.emergency());
        return assessment;
    }

    /**
     * Runs the configured analyzer; if it fails, the assessment continues without a specialty
     * recommendation instead of losing the patient's text.
     */
    private SymptomAnalyzer.Analysis analyzeSymptoms(String text) {
        try {
            SymptomAnalyzer.Analysis analysis = symptomAnalyzer.analyze(text);
            return analysis == null ? SymptomAnalyzer.Analysis.empty() : analysis;
        } catch (RuntimeException e) {
            log.warn("Symptom analyzer failed; persisting assessment without a specialty", e);
            return SymptomAnalyzer.Analysis.empty();
        }
    }

    private AssessmentResponse toResponse(AiAssessment assessment) {
        return assessmentMapper.toResponse(assessment, emergencyMessage(assessment),
                AssessmentMessages.DISCLAIMER);
    }

    /** The emergency copy is only meaningful when the flag is set ({@code emergencyMessage?}). */
    private static String emergencyMessage(AiAssessment assessment) {
        return assessment.isEmergency() ? AssessmentMessages.EMERGENCY_MESSAGE : null;
    }

    private AiAssessment requireOwn(Long userId, Long assessmentId) {
        return assessmentRepository.findByIdAndUserId(assessmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("ارزیابی یافت نشد"));
    }

    private Specialty specialtyNamed(String name) {
        return specialtyResolver.resolve(name).orElse(null);
    }
}
