package ir.ArkByte.hamyar.payment.repository;

import java.util.List;

import ir.ArkByte.hamyar.payment.domain.CancellationActor;
import ir.ArkByte.hamyar.payment.domain.CancellationPolicyRule;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CancellationPolicyRuleRepository extends JpaRepository<CancellationPolicyRule, Long> {
    List<CancellationPolicyRule> findByPolicyIdAndActorTypeOrderByMinimumMinutesBeforeAsc(
            Long policyId, CancellationActor actorType);
    List<CancellationPolicyRule> findByPolicyIdOrderByActorTypeAscMinimumMinutesBeforeAsc(Long policyId);
}
