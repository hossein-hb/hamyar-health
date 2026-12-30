package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.payment.api.dto.CommissionPolicyRequest;
import ir.ArkByte.hamyar.payment.api.dto.CommissionPolicyResponse;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.repository.CommissionPolicyRepository;
import ir.ArkByte.hamyar.payment.service.CommissionPolicyService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/** Commission policy validation, immutable versioning and monetary calculation. */
@ExtendWith(MockitoExtension.class)
class CommissionPolicyServiceTest {

    @Mock private CommissionPolicyRepository policies;
    @Mock private UserRepository users;

    private CommissionPolicyService service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new CommissionPolicyService(policies, users);
        admin = TestFixtures.user(1L, RoleName.ADMIN);
        org.mockito.Mockito.lenient().when(users.findById(1L)).thenReturn(Optional.of(admin));
    }

    @Test
    @DisplayName("a missing active policy is a clear 422 domain error")
    void missingActivePolicyIsDomainError() {
        when(policies.findFirstByActiveTrueOrderByVersionDesc()).thenReturn(Optional.empty());

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> service.requireActivePolicy());

        assertEquals("BIZ-010", exception.getCode());
        assertEquals("سیاست کارمزد نوبت هنوز توسط مدیر پیکربندی نشده است", exception.getMessage());
    }

    @Test
    @DisplayName("an inactive policy is rejected for payment")
    void inactivePolicyIsRejected() {
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"), admin);
        policy.deactivate();

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> service.calculateCommission(new BigDecimal("500000.00"), policy));

        assertEquals("سیاست کارمزد انتخاب‌شده غیرفعال است", exception.getMessage());
    }

    @Test
    @DisplayName("malformed persisted rates are rejected before any calculation")
    void invalidRateIsRejected() {
        for (String rate : new String[] {"-1.00", "100.00", "12.345"}) {
            CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal(rate), admin);

            assertThrows(BusinessRuleViolationException.class,
                    () -> service.calculateCommission(new BigDecimal("500000.00"), policy));
        }
    }

    @Test
    @DisplayName("commission uses decimal Toman arithmetic and HALF_UP two-decimal rounding")
    void commissionCalculationUsesDecimalRounding() {
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"), admin);

        assertEquals(new BigDecimal("50000.00"),
                service.calculateCommission(new BigDecimal("500000.00"), policy));
        assertEquals(new BigDecimal("10.01"),
                service.calculateCommission(new BigDecimal("100.05"), policy));
        assertEquals(new BigDecimal("0.00"),
                service.calculateCommission(new BigDecimal("0.05"), new CommissionPolicy(2L,
                        BigDecimal.ZERO, admin)));
    }

    @Test
    @DisplayName("gross price adds commission on top of the doctor NET fee")
    void grossPriceAddsCommissionOnTopOfNetFee() {
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("12.00"), admin);

        assertEquals(new BigDecimal("3000.00"),
                service.calculateCommission(new BigDecimal("25000.00"), policy));
        assertEquals(new BigDecimal("28000.00"),
                service.calculateGrossPrice(new BigDecimal("25000.00"), policy));
        assertEquals(new BigDecimal("112.06"),
                service.calculateGrossPrice(new BigDecimal("100.05"), policy));
    }

    @Test
    @DisplayName("zero commission keeps the NET fee as the gross price")
    void zeroCommissionKeepsNetAsGross() {
        CommissionPolicy zero = new CommissionPolicy(2L, BigDecimal.ZERO, admin);

        assertEquals(new BigDecimal("0.00"),
                service.calculateCommission(new BigDecimal("25000.00"), zero));
        assertEquals(new BigDecimal("25000.00"),
                service.calculateGrossPrice(new BigDecimal("25000.00"), zero));
    }

    @Test
    @DisplayName("fractional commission uses HALF_UP rounding before gross addition")
    void fractionalCommissionRoundsHalfUp() {
        CommissionPolicy onePercent = new CommissionPolicy(1L, new BigDecimal("0.50"), admin);

        assertEquals(new BigDecimal("0.01"),
                service.calculateCommission(new BigDecimal("1.00"), onePercent));
        assertEquals(new BigDecimal("1.01"),
                service.calculateGrossPrice(new BigDecimal("1.00"), onePercent));
        assertEquals(new BigDecimal("110.06"),
                service.calculateGrossPrice(new BigDecimal("100.05"),
                        new CommissionPolicy(2L, new BigDecimal("10.00"), admin)));
    }

    @Test
    @DisplayName("maximum supported amount at zero commission stays representable")
    void maximumAmountBoundary() {
        CommissionPolicy zero = new CommissionPolicy(2L, BigDecimal.ZERO, admin);
        BigDecimal max = new BigDecimal("99999999999999999.99");

        assertEquals(0, max.compareTo(service.calculateGrossPrice(max, zero)));
    }

    @Test
    @DisplayName("zero or negative payment amounts are rejected")
    void nonPositiveAmountIsRejected() {
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"), admin);

        assertThrows(BusinessRuleViolationException.class,
                () -> service.calculateCommission(BigDecimal.ZERO, policy));
        assertThrows(BusinessRuleViolationException.class,
                () -> service.calculateCommission(new BigDecimal("-5.00"), policy));
    }

    @Test
    @DisplayName("creating a policy validates the rate and activates a new immutable version")
    void createAndActivateVersionsPolicy() {
        CommissionPolicy old = new CommissionPolicy(1L, new BigDecimal("7.50"), admin);
        when(policies.findFirstByActiveTrueOrderByVersionDesc()).thenReturn(Optional.of(old));
        when(policies.findLatestVersion()).thenReturn(1L);
        when(policies.save(any(CommissionPolicy.class))).thenAnswer(call -> call.getArgument(0));
        when(policies.saveAndFlush(any(CommissionPolicy.class))).thenAnswer(call -> call.getArgument(0));

        CommissionPolicyResponse response = service.createAndActivate(1L,
                new CommissionPolicyRequest(new BigDecimal("9.25")));

        assertEquals(2L, response.version());
        assertEquals(new BigDecimal("9.25"), response.rate());
        assertTrue(response.active());
        assertFalse(old.isActive());
        verify(policies).save(old);
        verify(policies).saveAndFlush(any(CommissionPolicy.class));
    }

    @Test
    @DisplayName("invalid policy creation rates are rejected without saving")
    void invalidCreationRatesAreRejected() {
        for (BigDecimal rate : new BigDecimal[] {null, new BigDecimal("-0.01"),
                new BigDecimal("100.00"), new BigDecimal("10.123")}) {
            assertThrows(BusinessRuleViolationException.class,
                    () -> service.createAndActivate(1L, new CommissionPolicyRequest(rate)));
        }
        verify(policies, never()).saveAndFlush(any(CommissionPolicy.class));
    }

    @Test
    @DisplayName("only an admin can read or create a policy")
    void nonAdminIsForbidden() {
        when(users.findById(2L)).thenReturn(Optional.of(TestFixtures.user(2L, RoleName.PATIENT)));

        assertThrows(ForbiddenOperationException.class, () -> service.current(2L));
        assertThrows(ForbiddenOperationException.class,
                () -> service.createAndActivate(2L, new CommissionPolicyRequest(new BigDecimal("10.00"))));
    }

    @Test
    @DisplayName("current policy returns 404 when no active policy exists")
    void currentPolicyMissingIsNotFound() {
        when(policies.findFirstByActiveTrueOrderByVersionDesc()).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.current(1L));
    }

    @Test
    @DisplayName("requireActivePolicy returns the validated active policy")
    void requireActivePolicyReturnsValidatedPolicy() {
        CommissionPolicy policy = new CommissionPolicy(3L, new BigDecimal("12.50"), admin);
        when(policies.findFirstByActiveTrueOrderByVersionDesc()).thenReturn(Optional.of(policy));

        assertSame(policy, service.requireActivePolicy());
    }
}
