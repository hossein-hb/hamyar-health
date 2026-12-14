package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.payment.api.dto.CancellationPolicyRequest;
import ir.ArkByte.hamyar.payment.api.dto.CancellationPolicyResponse;
import ir.ArkByte.hamyar.payment.api.dto.CancellationRuleRequest;
import ir.ArkByte.hamyar.payment.domain.CancellationActor;
import ir.ArkByte.hamyar.payment.domain.CancellationPolicy;
import ir.ArkByte.hamyar.payment.domain.CancellationPolicyRule;
import ir.ArkByte.hamyar.payment.repository.CancellationPolicyRepository;
import ir.ArkByte.hamyar.payment.repository.CancellationPolicyRuleRepository;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CancellationPolicyService {

    private static final BigDecimal DEFAULT_HAMYAR_SPLIT = new BigDecimal("30.00");
    private static final BigDecimal DEFAULT_DOCTOR_SPLIT = new BigDecimal("70.00");

    private final CancellationPolicyRepository policies;
    private final CancellationPolicyRuleRepository rules;
    private final UserRepository users;
    private final AuditService auditService;

    public CancellationPolicyService(CancellationPolicyRepository policies,
                                     CancellationPolicyRuleRepository rules,
                                     UserRepository users, AuditService auditService) {
        this.policies = policies;
        this.rules = rules;
        this.users = users;
        this.auditService = auditService;
    }

    public Optional<CancellationPolicy> activePolicy() {
        return policies.findFirstByActiveTrueOrderByVersionDesc();
    }

    public CancellationPolicyResponse current(Long adminId) {
        requireAdmin(adminId);
        CancellationPolicy policy = activePolicy()
                .orElseThrow(() -> new ResourceNotFoundException("سیاست لغو نوبت فعال پیکربندی نشده است"));
        return response(policy);
    }

    public Optional<CancellationPolicyRule> selectedRule(CancellationPolicy policy,
                                                          CancellationActor actor,
                                                          long minutesUntilStart) {
        if (actor == CancellationActor.SYSTEM) {
            return Optional.empty();
        }
        return rules.findByPolicyIdAndActorTypeOrderByMinimumMinutesBeforeAsc(policy.getId(), actor)
                .stream()
                .filter(rule -> rule.getMinimumMinutesBefore() <= minutesUntilStart)
                .max(Comparator.comparing(CancellationPolicyRule::getMinimumMinutesBefore));
    }

    @Transactional
    public CancellationPolicyResponse createAndActivate(Long adminId, CancellationPolicyRequest request) {
        User admin = requireAdmin(adminId);
        BigDecimal hamyarShare = normalizeRate(request.hamyarPenaltyShareRate() == null
                && request.doctorPenaltyShareRate() == null
                ? DEFAULT_HAMYAR_SPLIT : request.hamyarPenaltyShareRate());
        BigDecimal doctorShare = normalizeRate(request.hamyarPenaltyShareRate() == null
                && request.doctorPenaltyShareRate() == null
                ? DEFAULT_DOCTOR_SPLIT : request.doctorPenaltyShareRate());
        if (hamyarShare.add(doctorShare).compareTo(new BigDecimal("100.00")) != 0) {
            throw new BusinessRuleViolationException("سهم پلتفرم و پزشک از جریمه باید جمعاً ۱۰۰ درصد باشد");
        }
        validateRules(request.patientRules(), "PATIENT");
        validateRules(request.doctorRules(), "DOCTOR");

        policies.findFirstByActiveTrueOrderByVersionDesc().ifPresent(active -> {
            active.deactivate();
            policies.save(active);
        });
        long version = policies.findLatestVersion() + 1;
        CancellationPolicy policy = policies.saveAndFlush(
                new CancellationPolicy(version, hamyarShare, doctorShare, admin));
        List<CancellationPolicyRule> newRules = new ArrayList<>();
        request.patientRules().forEach(rule -> newRules.add(toRule(policy, CancellationActor.PATIENT, rule)));
        request.doctorRules().forEach(rule -> newRules.add(toRule(policy, CancellationActor.DOCTOR, rule)));
        rules.saveAll(newRules);
        auditService.recordActor(adminId);
        return response(policy);
    }

    private User requireAdmin(Long userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر مدیر یافت نشد"));
        if (user.getRole() == null || user.getRole().getName() != RoleName.ADMIN) {
            throw new ForbiddenOperationException("این عملیات فقط برای مدیر مجاز است");
        }
        return user;
    }

    private static CancellationPolicyRule toRule(CancellationPolicy policy, CancellationActor actor,
                                                  CancellationRuleRequest request) {
        return new CancellationPolicyRule(policy, actor, request.minimumMinutesBefore(),
                normalizeRate(request.penaltyRate()));
    }

    private static void validateRules(List<CancellationRuleRequest> source, String actor) {
        if (source == null || source.isEmpty()) {
            throw new BusinessRuleViolationException("برای «" + actor + "» باید حداقل یک قاعده لغو ثبت شود");
        }
        if (source.stream().anyMatch(rule -> rule.minimumMinutesBefore() == null
                || rule.minimumMinutesBefore() < 0 || rule.penaltyRate() == null)) {
            throw new BusinessRuleViolationException("قاعده لغو دارای مقادیر نامعتبر است");
        }
        if (source.stream().map(CancellationRuleRequest::minimumMinutesBefore).distinct().count()
                != source.size()) {
            throw new BusinessRuleViolationException("آستانه‌های زمانی تکراری مجاز نیستند");
        }
        if (source.stream().noneMatch(rule -> rule.minimumMinutesBefore() == 0)) {
            throw new BusinessRuleViolationException("برای هر نقش باید قاعده پشتیبان از صفر دقیقه وجود داشته باشد");
        }
        source.forEach(rule -> normalizeRate(rule.penaltyRate()));
    }

    private static BigDecimal normalizeRate(BigDecimal raw) {
        if (raw == null || raw.signum() < 0 || raw.compareTo(new BigDecimal("100")) > 0) {
            throw new BusinessRuleViolationException("درصد سیاست باید بین صفر تا ۱۰۰ باشد");
        }
        try {
            return raw.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new BusinessRuleViolationException("درصد سیاست حداکثر دو رقم اعشار دارد");
        }
    }

    private CancellationPolicyResponse response(CancellationPolicy policy) {
        List<CancellationPolicyRule> all = rules.findByPolicyIdOrderByActorTypeAscMinimumMinutesBeforeAsc(
                policy.getId());
        return new CancellationPolicyResponse(policy.getId(), policy.getVersion(), policy.isActive(),
                policy.getHamyarPenaltyShareRate(), policy.getDoctorPenaltyShareRate(),
                all.stream().filter(rule -> rule.getActorType() == CancellationActor.PATIENT)
                        .map(rule -> new CancellationPolicyResponse.Rule(rule.getMinimumMinutesBefore(),
                                rule.getPenaltyRate())).toList(),
                all.stream().filter(rule -> rule.getActorType() == CancellationActor.DOCTOR)
                        .map(rule -> new CancellationPolicyResponse.Rule(rule.getMinimumMinutesBefore(),
                                rule.getPenaltyRate())).toList(), policy.getCreatedAt());
    }
}
