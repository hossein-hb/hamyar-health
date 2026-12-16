package ir.ArkByte.hamyar.appointment.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.appointment.api.dto.ConfirmBookingProposalRequest;
import ir.ArkByte.hamyar.appointment.api.dto.UpdateBookingProposalRequest;
import ir.ArkByte.hamyar.appointment.api.dto.VoiceBookingRequest;
import ir.ArkByte.hamyar.appointment.api.dto.VoiceBookingResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.BookingProposal;
import ir.ArkByte.hamyar.appointment.domain.BookingProposalStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.BookingProposalRepository;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.integration.SpeechToTextClient;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotSpecifications;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorSpecifications;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.doctor.service.SlotTypes;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Voice and text booking proposals (Sprint 3: 3.6.1-3.6.5; Sprint 4: 4.1.5; ERD D27).
 *
 * <p>A proposal is always persisted, even when nothing could be extracted, so the conversation is
 * resumable. Confirming re-validates the slot inside the booking transaction; a taken slot leaves
 * the proposal in {@code DRAFT} so the user can choose another one.</p>
 */
@Service
@Transactional(readOnly = true)
public class BookingProposalService {

    private static final List<AppointmentStatus> ACTIVE_STATUSES =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED,
                    AppointmentStatus.PENDING_PAYMENT);

    private final BookingProposalRepository proposalRepository;
    private final AppointmentRepository appointmentRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final DoctorRepository doctorRepository;
    private final SpecialtyRepository specialtyRepository;
    private final UserRepository userRepository;
    private final AppointmentMapper appointmentMapper;
    private final AppointmentService appointmentService;
    private final VoiceIntentParser intentParser;
    private final SpeechToTextClient speechToTextClient;
    private final Clock clock;
    private final ZoneId zone;

    public BookingProposalService(BookingProposalRepository proposalRepository,
                                  AppointmentRepository appointmentRepository,
                                  AvailabilitySlotRepository slotRepository,
                                  DoctorRepository doctorRepository,
                                  SpecialtyRepository specialtyRepository,
                                  UserRepository userRepository,
                                  AppointmentMapper appointmentMapper,
                                  AppointmentService appointmentService,
                                  VoiceIntentParser intentParser,
                                  SpeechToTextClient speechToTextClient,
                                  Clock clock, ZoneId zone) {
        this.proposalRepository = proposalRepository;
        this.appointmentRepository = appointmentRepository;
        this.slotRepository = slotRepository;
        this.doctorRepository = doctorRepository;
        this.specialtyRepository = specialtyRepository;
        this.userRepository = userRepository;
        this.appointmentMapper = appointmentMapper;
        this.appointmentService = appointmentService;
        this.intentParser = intentParser;
        this.speechToTextClient = speechToTextClient;
        this.clock = clock;
        this.zone = zone;
    }

    /** Sprint 3: POST /voice-assistant/appointments - text variant. */
    @Transactional
    public VoiceBookingResponse createFromText(Long userId, VoiceBookingRequest request) {
        if (request == null || request.text() == null || request.text().isBlank()) {
            throw new BusinessRuleViolationException("متن درخواست لازم است");
        }
        return propose(userId, request.text());
    }

    /** Sprint 3: POST /voice-assistant/appointments - audio variant (stubbed speech-to-text). */
    @Transactional
    public VoiceBookingResponse createFromAudio(Long userId, MultipartFile audio) {
        String transcript = speechToTextClient.transcribe(audio);
        if (transcript == null || transcript.isBlank()) {
            throw new BusinessRuleViolationException("متنی از فایل صوتی تشخیص داده نشد");
        }
        return propose(userId, transcript);
    }

    /** Sprint 4: Backend STT fallback - transcribe audio using configured STT provider. */
    @Transactional
    public String transcribeAudio(MultipartFile audio) {
        return speechToTextClient.transcribe(audio);
    }

    /** Sprint 3: GET /voice-assistant/appointments/{proposalId} - lazily expires stale drafts. */
    @Transactional
    public BookingProposalResponse get(Long userId, Long proposalId) {
        BookingProposal proposal = requireOwn(userId, proposalId);
        expireIfStale(proposal, clock.instant());
        return appointmentMapper.toProposalResponse(proposal);
    }

    /** Sprint 3: PUT /voice-assistant/appointments/{proposalId} - refine doctor, slot and type. */
    @Transactional(noRollbackFor = ConflictException.class)
    public BookingProposalResponse update(Long userId, Long proposalId,
                                          UpdateBookingProposalRequest request) {
        BookingProposal proposal = requireDraft(userId, proposalId);
        Instant now = clock.instant();

        Doctor doctor = request.doctorId() == null
                ? proposal.getDoctor() : requireVerifiedDoctor(request.doctorId());
        AvailabilitySlot slot = request.slotId() == null
                ? proposal.getSlot() : requireSlot(request.slotId());

        if (slot != null) {
            if (doctor == null) {
                doctor = slot.getDoctor();
            }
            if (!slot.getDoctor().getId().equals(doctor.getId())) {
                throw new BusinessRuleViolationException("این بازه متعلق به پزشک انتخاب‌شده نیست");
            }
            appointmentRepository.expireDueForSlot(slot.getId(), now);
            appointmentRepository.expireDueForPatient(userId, now);
            if (!slot.isOpen() || !slot.getStartAt().isAfter(now)) {
                throw new BusinessRuleViolationException("این بازه قابل رزرو نیست");
            }
            if (appointmentRepository.existsActiveBySlotIdAt(slot.getId(), ACTIVE_STATUSES, now)) {
                throw ConflictException.slotTaken();
            }
            if (request.sessionType() != null
                    && !SlotTypes.accepts(slot.getSessionType(), request.sessionType())) {
                throw new BusinessRuleViolationException("نوع جلسه با این بازه سازگار نیست");
            }
        }

        appointmentMapper.applyProposalUpdate(proposal, doctor, slot, request.sessionType());
        if (proposal.getSpecialty() == null && doctor != null) {
            proposal.setSpecialty(doctor.getSpecialty());
        }
        return appointmentMapper.toProposalResponse(proposalRepository.save(proposal));
    }

    /**
     * Sprint 3: POST /voice-assistant/appointments/{proposalId}/confirm - books exactly like
     * API 3.5.2 and marks the proposal {@code CONFIRMED} with the created appointment. The
     * appointment itself is {@code PENDING_PAYMENT}; its session, reminder and notification start
     * only after payment confirmation.
     */
    @Transactional(noRollbackFor = ConflictException.class)
    public BookAppointmentResponse confirm(Long userId, Long proposalId,
                                           ConfirmBookingProposalRequest request) {
        BookingProposal proposal = requireDraft(userId, proposalId);
        AvailabilitySlot slot = proposal.getSlot();
        Doctor doctor = proposal.getDoctor();
        if (slot == null || doctor == null) {
            throw new BusinessRuleViolationException(
                    "برای تایید پیشنهاد، پزشک و بازه زمانی لازم است");
        }
        ConsultationType sessionType = proposal.getSessionType() != null
                ? proposal.getSessionType() : concreteTypeOf(slot);
        Instant now = clock.instant();
        appointmentRepository.expireDueForSlot(slot.getId(), now);
        appointmentRepository.expireDueForPatient(userId, now);
        if (appointmentRepository.existsActiveBySlotIdAt(slot.getId(), ACTIVE_STATUSES, now)) {
            throw ConflictException.slotTaken();
        }

        BookAppointmentRequest booking = new BookAppointmentRequest(doctor.getId(), slot.getId(),
                sessionType,
                proposal.getAssessment() == null ? null : proposal.getAssessment().getId(),
                request == null ? null : request.shareSummaryWithDoctor());
        BookAppointmentResponse booked = appointmentService.book(userId, booking);

        Appointment appointment = appointmentRepository.findById(booked.id())
                .orElseThrow(() -> new ResourceNotFoundException("نوبت ثبت‌شده یافت نشد"));
        proposal.setStatus(BookingProposalStatus.CONFIRMED);
        proposal.setAppointment(appointment);
        proposalRepository.save(proposal);
        return booked;
    }

    /** Sprint 3: DELETE /voice-assistant/appointments/{proposalId} - discard the proposal. */
    @Transactional
    public void reject(Long userId, Long proposalId) {
        BookingProposal proposal = requireDraft(userId, proposalId);
        proposal.setStatus(BookingProposalStatus.REJECTED);
        proposalRepository.save(proposal);
    }

    /**
     * Sprint 4: the referral step of an assessment (4.1.5) - a draft proposal with the suggested
     * specialty and the assessment linked, continuing in the 3.6 flow.
     */
    @Transactional
    public BookingProposalResponse createFromAssessment(Long userId, AiAssessment assessment,
                                                        ConsultationType sessionType) {
        if (assessment.getRecommendedSpecialty() == null) {
            throw new BusinessRuleViolationException(
                    "برای این ارزیابی تخصصی پیشنهاد نشده است");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        BookingProposal proposal = appointmentMapper.toNewProposal(user, assessment.getSymptomText());
        proposal.setAssessment(assessment);
        proposal.setSpecialty(assessment.getRecommendedSpecialty());
        proposal.setSessionType(sessionType);
        prefill(proposal, assessment.getRecommendedSpecialty(), sessionType, clock.instant());
        return appointmentMapper.toProposalResponse(proposalRepository.save(proposal));
    }

    /**
     * Real booking options for the booking assistant (B3-13): verified doctors of the specialty
     * with open, future, unbooked slots of the requested type inside the window, earliest first.
     * Never books; at most {@code limit} candidates are returned.
     */
    public List<Candidate> findCandidates(Specialty specialty, ConsultationType sessionType,
                                          Instant from, Instant to, Instant now, int limit) {
        SlotSessionType slotType = SlotTypes.of(sessionType);
        List<Doctor> doctors = doctorRepository.findAll(
                        DoctorSpecifications.verified(specialty.getId(), slotType, null,
                                from, to, null, null, null, now),
                        PageRequest.of(0, 20)).getContent();
        List<Candidate> result = new java.util.ArrayList<>();
        for (Doctor doctor : doctors) {
            if (result.size() >= limit) {
                break;
            }
            List<AvailabilitySlot> slots = slotRepository.findAll(
                    AvailabilitySlotSpecifications.open(doctor.getId(), from, to, slotType, now),
                    Sort.by("startAt").ascending());
            for (AvailabilitySlot slot : slots) {
                if (appointmentRepository.existsActiveBySlotIdAt(slot.getId(), ACTIVE_STATUSES, now)) {
                    continue;
                }
                result.add(new Candidate(doctor, slot));
                if (result.size() >= limit) {
                    break;
                }
            }
        }
        return result;
    }

    /**
     * The booking assistant opens the same kind of DRAFT proposal as {@link #createFromText}: the
     * assessment is linked and the earliest candidate pre-fills doctor, slot and concrete type.
     * Nothing is booked until the user confirms through the existing confirm endpoint.
     */
    @Transactional
    public BookingProposalResponse createFromAssistant(Long userId, AiAssessment assessment,
                                                       String originalRequest,
                                                       ConsultationType sessionType,
                                                       Candidate candidate) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        BookingProposal proposal = appointmentMapper.toNewProposal(user, originalRequest);
        proposal.setAssessment(assessment);
        proposal.setSpecialty(candidate.doctor().getSpecialty());
        ConsultationType concrete = sessionType != null
                ? sessionType : SlotTypes.concreteOf(candidate.slot().getSessionType());
        appointmentMapper.applyProposalUpdate(proposal, candidate.doctor(), candidate.slot(),
                concrete);
        return appointmentMapper.toProposalResponse(proposalRepository.save(proposal));
    }

    private VoiceBookingResponse propose(Long userId, String text) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        Instant now = clock.instant();
        VoiceIntentParser.Intent intent = intentParser.parse(text, now, zone);

        BookingProposal proposal = appointmentMapper.toNewProposal(user, text);
        Specialty specialty = specialtyNamed(intent.specialtyName());
        proposal.setSpecialty(specialty);
        proposal.setSessionType(intent.sessionType());
        if (specialty != null) {
            prefill(proposal, specialty, intent.sessionType(), now);
        }
        return appointmentMapper.toVoiceBooking(text, proposalRepository.save(proposal));
    }

    /**
     * Pre-fills doctor and slot when a concrete suggestion exists: the earliest free slot of a
     * VERIFIED doctor of the specialty inside the requested day window.
     */
    private void prefill(BookingProposal proposal, Specialty specialty, ConsultationType sessionType,
                         Instant now) {
        Instant from = now;
        Instant to = null;
        List<Doctor> doctors = doctorRepository.findAll(DoctorSpecifications.verified(specialty.getId(),
                SlotTypes.of(sessionType), null, from, to, null, null, null, now),
                PageRequest.of(0, 20)).getContent();
        for (Doctor doctor : doctors) {
            List<AvailabilitySlot> slots = slotRepository.findAll(
                    AvailabilitySlotSpecifications.open(doctor.getId(), from, to,
                            SlotTypes.of(sessionType), now),
                    Sort.by("startAt").ascending());
            Optional<AvailabilitySlot> free = slots.stream()
                    .filter(slot -> !appointmentRepository.existsActiveBySlotIdAt(slot.getId(),
                            ACTIVE_STATUSES, now))
                    .findFirst();
            if (free.isPresent()) {
                AvailabilitySlot slot = free.get();
                ConsultationType concrete = sessionType != null
                        ? sessionType : SlotTypes.concreteOf(slot.getSessionType());
                appointmentMapper.applyProposalUpdate(proposal, doctor, slot, concrete);
                return;
            }
        }
    }

    private void expireIfStale(BookingProposal proposal, Instant now) {
        AvailabilitySlot slot = proposal.getSlot();
        if (proposal.getStatus() == BookingProposalStatus.DRAFT && slot != null
                && !slot.getStartAt().isAfter(now)) {
            proposal.setStatus(BookingProposalStatus.EXPIRED);
            proposalRepository.save(proposal);
        }
    }

    private ConsultationType concreteTypeOf(AvailabilitySlot slot) {
        ConsultationType concrete = SlotTypes.concreteOf(slot.getSessionType());
        if (concrete == null) {
            throw new BusinessRuleViolationException("نوع جلسه را انتخاب کنید");
        }
        return concrete;
    }

    private BookingProposal requireOwn(Long userId, Long proposalId) {
        return proposalRepository.findByIdAndUserId(proposalId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("پیشنهاد یافت نشد"));
    }

    private BookingProposal requireDraft(Long userId, Long proposalId) {
        BookingProposal proposal = requireOwn(userId, proposalId);
        if (proposal.getStatus() != BookingProposalStatus.DRAFT) {
            throw ConflictException.invalidState("این پیشنهاد دیگر قابل تغییر نیست");
        }
        return proposal;
    }

    private AvailabilitySlot requireSlot(Long slotId) {
        return slotRepository.findById(slotId)
                .orElseThrow(() -> new ResourceNotFoundException("بازه انتخاب‌شده یافت نشد"));
    }

    private Doctor requireVerifiedDoctor(Long doctorId) {
        return doctorRepository.findByIdAndVerificationStatus(doctorId,
                        DoctorVerificationStatus.VERIFIED)
                .orElseThrow(() -> new ResourceNotFoundException("پزشک یافت نشد"));
    }

    private Specialty specialtyNamed(String name) {
        if (name == null) {
            return null;
        }
        return specialtyRepository.findByNameIgnoreCase(name).orElse(null);
    }

    /** One real booking option read from the database (the booking assistant). */
    public record Candidate(Doctor doctor, AvailabilitySlot slot) {
    }
}
