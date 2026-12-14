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

/** ADMIN-managed immutable policy versions used only by future appointment payments. */
@Service
@Transactional(readOnly = true)
public class CommissionPolicyService {

    private final CommissionPolicyRepository policies;
    private final UserRepository users;

    public CommissionPolicyService(CommissionPolicyRepository policies, UserRepository users) {
        this.policies = policies;
        this.users = users;
    }

    public Optional<CommissionPolicy> activePolicy() {
        return policies.findFirstByActiveTrueOrderByVersionDesc();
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
                || rawRate.compareTo(new BigDecimal("100")) >= 0) {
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
