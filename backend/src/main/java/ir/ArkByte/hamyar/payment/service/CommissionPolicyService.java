package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.payment.api.dto.CommissionPolicyRequest;
import ir.ArkByte.hamyar.payment.api.dto.CommissionPolicyResponse;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.repository.CommissionPolicyRepository;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** ADMIN-managed immutable commission policy versions used by appointment payments. */
@Service
@Transactional(readOnly = true)
public class CommissionPolicyService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final CommissionPolicyRepository policies;
    private final UserRepository users;

    public CommissionPolicyService(CommissionPolicyRepository policies, UserRepository users) {
        this.policies = policies;
        this.users = users;
    }

    public Optional<CommissionPolicy> activePolicy() {
        return policies.findFirstByActiveTrueOrderByVersionDesc();
    }

    /** Returns the active policy after validating that it can be used for a payment. */
    public CommissionPolicy requireActivePolicy() {
        CommissionPolicy policy = policies.findFirstByActiveTrueOrderByVersionDesc()
                .orElseThrow(() -> new BusinessRuleViolationException(
                        "سیاست کارمزد نوبت هنوز توسط مدیر پیکربندی نشده است"));
        validatePolicyForPayment(policy);
        return policy;
    }

    /** Rejects an inactive or malformed policy with a domain error instead of a database error. */
    public void validatePolicyForPayment(CommissionPolicy policy) {
        if (policy == null) {
            throw new BusinessRuleViolationException("سیاست کارمزد نوبت هنوز توسط مدیر پیکربندی نشده است");
        }
        if (!policy.isActive()) {
            throw new BusinessRuleViolationException("سیاست کارمزد انتخاب‌شده غیرفعال است");
        }
        normalizeRate(policy.getRate());
    }

    /**
     * Calculates the platform commission on the doctor's NET fee in Toman with two-decimal
     * HALF_UP rounding.
     */
    public BigDecimal calculateCommission(BigDecimal doctorNetAmount, CommissionPolicy policy) {
        validatePolicyForPayment(policy);
        if (doctorNetAmount == null || doctorNetAmount.signum() <= 0) {
            throw new BusinessRuleViolationException("مبلغ پرداخت باید بیشتر از صفر تومان باشد");
        }
        return doctorNetAmount.multiply(policy.getRate()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    /**
     * Calculates the GROSS patient price: doctor NET fee plus the commission calculated on that
     * NET fee (add-on model).
     */
    public BigDecimal calculateGrossPrice(BigDecimal doctorNetAmount, CommissionPolicy policy) {
        BigDecimal commission = calculateCommission(doctorNetAmount, policy);
        return doctorNetAmount.setScale(2, RoundingMode.UNNECESSARY).add(commission);
    }

    public CommissionPolicyResponse current(Long adminId) {
        requireAdmin(adminId);
        return policies.findFirstByActiveTrueOrderByVersionDesc()
                .map(CommissionPolicyService::response)
                .orElseThrow(() -> new ResourceNotFoundException("سیاست کارمزد فعال پیکربندی نشده است"));
    }

    @Transactional
    public CommissionPolicyResponse createAndActivate(Long adminId, CommissionPolicyRequest request) {
        User admin = requireAdmin(adminId);
        BigDecimal rate = normalizeRate(request.rate());
        policies.findFirstByActiveTrueOrderByVersionDesc().ifPresent(policy -> {
            policy.deactivate();
            policies.save(policy);
        });
        long version = policies.findLatestVersion() + 1;
        CommissionPolicy policy = policies.saveAndFlush(new CommissionPolicy(version, rate, admin));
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

    private static BigDecimal normalizeRate(BigDecimal rawRate) {
        if (rawRate == null || rawRate.compareTo(BigDecimal.ZERO) < 0
                || rawRate.compareTo(HUNDRED) >= 0) {
            throw new BusinessRuleViolationException("درصد کارمزد باید از صفر تا کمتر از صد باشد");
        }
        try {
            return rawRate.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new BusinessRuleViolationException("درصد کارمزد باید حداکثر دو رقم اعشار داشته باشد");
        }
    }

    private static CommissionPolicyResponse response(CommissionPolicy policy) {
        return new CommissionPolicyResponse(policy.getId(), policy.getVersion(), policy.getRate(),
                policy.isActive(), policy.getCreatedAt());
    }
}
