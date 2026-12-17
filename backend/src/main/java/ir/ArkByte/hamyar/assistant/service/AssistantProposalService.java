package ir.ArkByte.hamyar.assistant.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService.Candidate;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService.CandidateFilters;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.assessment.service.AssessmentService;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse.AssistantOptionResponse;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.location.domain.Address;
import ir.ArkByte.hamyar.location.domain.City;
import ir.ArkByte.hamyar.location.domain.Province;
import ir.ArkByte.hamyar.location.repository.CityRepository;
import ir.ArkByte.hamyar.location.repository.ProvinceRepository;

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

    /** Additional patient constraints extracted by the deterministic fallback. */
    public record Constraints(String doctorName, String locationHint, LocalTime timeFrom,
                              LocalTime timeTo) {
        public static Constraints none() {
            return new Constraints(null, null, null, null);
        }
    }

    private static final int MAX_OPTIONS = 3;

    private final BookingProposalService proposalService;
    private final AssessmentService assessmentService;
    private final CityRepository cityRepository;
    private final ProvinceRepository provinceRepository;
    private final Clock clock;

    public AssistantProposalService(BookingProposalService proposalService,
                                    AssessmentService assessmentService,
                                    CityRepository cityRepository,
                                    ProvinceRepository provinceRepository,
                                    Clock clock) {
        this.proposalService = proposalService;
        this.assessmentService = assessmentService;
        this.cityRepository = cityRepository;
        this.provinceRepository = provinceRepository;
        this.clock = clock;
    }

    /** Returns null when no verified doctor has a free slot matching all constraints. */
    @Transactional
    public Result propose(Long userId, Specialty specialty, ConsultationType type, Instant from,
                          Instant to, String problem, String originalRequest, ZoneId zone,
                          Constraints constraints) {
        Instant now = clock.instant();
        Constraints limits = constraints == null ? Constraints.none() : constraints;
        CandidateFilters filters = filtersOf(limits);
        List<Candidate> found = proposalService.findCandidates(specialty, type, from, to, now,
                MAX_OPTIONS, filters, zone);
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

    private CandidateFilters filtersOf(Constraints constraints) {
        String doctorName = blankToNull(constraints.doctorName());
        LocalTime timeFrom = constraints.timeFrom();
        LocalTime timeTo = constraints.timeTo();
        String hint = blankToNull(constraints.locationHint());
        if (hint == null) {
            return new CandidateFilters(doctorName, null, null, null, null, timeFrom, timeTo);
        }

        String normalizedHint = normalize(hint);
        Long provinceId = null;
        Long cityId = null;
        String districtKey = null;
        String matchedProvinceName = null;
        String matchedCityName = null;

        for (Province province : provinceRepository.findAll()) {
            String provinceName = normalize(province.getName());
            if (!provinceName.isEmpty() && normalizedHint.contains(provinceName)) {
                provinceId = province.getId();
                matchedProvinceName = provinceName;
                break;
            }
        }
        for (City city : cityRepository.findAll()) {
            String cityName = normalize(city.getName());
            if (!cityName.isEmpty() && normalizedHint.contains(cityName)) {
                cityId = city.getId();
                matchedCityName = cityName;
                if (city.getProvince() != null) {
                    provinceId = city.getProvince().getId();
                }
                break;
            }
        }
        if (containsAny(normalizedHint, "منطقه", "محله", "خیابان", "کوچه", "بلوار")) {
            String districtPart = normalizedHint;
            if (matchedCityName != null) {
                districtPart = districtPart.replace(matchedCityName, " ");
            }
            if (matchedProvinceName != null) {
                districtPart = districtPart.replace(matchedProvinceName, " ");
            }
            districtPart = districtPart.replaceAll("[،,\\-]+", " ").replaceAll("\\s+", " ").trim();
            if (!districtPart.isEmpty()) {
                districtKey = Address.keyOf(districtPart);
            }
        }
        return new CandidateFilters(doctorName, provinceId, cityId, districtKey, normalizedHint,
                timeFrom, timeTo);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static boolean containsAny(String text, String... words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replace('ي', 'ی')
                .replace('ك', 'ک')
                .replace('\u200c', ' ')
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }
}
