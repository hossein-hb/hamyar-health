package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.payment.api.AdminPaymentController;
import ir.ArkByte.hamyar.payment.api.FinancialController;
import ir.ArkByte.hamyar.payment.api.DoctorWithdrawalController;
import ir.ArkByte.hamyar.payment.api.PaymentController;
import ir.ArkByte.hamyar.payment.api.dto.PatientRefundResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentCallbackResponse;
import ir.ArkByte.hamyar.payment.api.dto.DoctorWithdrawalResponse;
import ir.ArkByte.hamyar.payment.api.dto.CommissionPolicyResponse;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.service.PaymentService;
import ir.ArkByte.hamyar.payment.service.CommissionPolicyService;
import ir.ArkByte.hamyar.payment.service.FinancialQueryService;
import ir.ArkByte.hamyar.payment.service.RefundQueryService;
import ir.ArkByte.hamyar.payment.service.DoctorWithdrawalService;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.wallet.api.DoctorWalletController;
import ir.ArkByte.hamyar.wallet.api.WalletController;
import ir.ArkByte.hamyar.wallet.api.dto.DoctorWalletResponse;
import ir.ArkByte.hamyar.wallet.api.dto.DoctorWalletTransactionResponse;
import ir.ArkByte.hamyar.wallet.service.DoctorWalletService;
import ir.ArkByte.hamyar.wallet.service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.PostMapping;

@WebMvcTest({WalletController.class, DoctorWalletController.class, PaymentController.class,
        AdminPaymentController.class, FinancialController.class, DoctorWithdrawalController.class})
class WalletPaymentSecurityTest extends WebMvcTestSupport {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private WalletService walletService;
    @MockitoBean private DoctorWalletService doctorWalletService;
    @MockitoBean private PaymentService paymentService;
    @MockitoBean private RefundQueryService refundQueryService;
    @MockitoBean private ir.ArkByte.hamyar.payment.service.PatientTransactionHistoryService transactionHistoryService;
    @MockitoBean private CommissionPolicyService commissionPolicyService;
    @MockitoBean private FinancialQueryService financialQueryService;
    @MockitoBean private DoctorWithdrawalService doctorWithdrawalService;

    @Test
    void doctorCanCreateAndReadOnlyOwnWithdrawalEndpoints() throws Exception {
        var response = new DoctorWithdrawalResponse(31L, new java.math.BigDecimal("25.00"),
                "COMPLETED", "IRT", "SIMULATED", "************1234",
                "IR" + "*".repeat(20) + "5678", new java.math.BigDecimal("75.00"),
                java.math.BigDecimal.ZERO, NOW, NOW);
        when(doctorWithdrawalService.create(eq(USER_ID), eq("withdraw-key"), any()))
                .thenReturn(response);
        when(doctorWithdrawalService.get(USER_ID, 31L)).thenReturn(response);

        mockMvc.perform(post("/doctors/me/withdrawals").with(as(RoleName.DOCTOR))
                        .header("Idempotency-Key", "withdraw-key")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"amount\":25.00,\"cardNumber\":\"6037991234567897\","
                                + "\"iban\":\"IR001234567890123456789012\"}"))
                .andExpect(status().isCreated())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.maskedCardNumber").value("************1234"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.maskedIban").value("IR********************5678"));
        mockMvc.perform(get("/doctors/me/withdrawals/31").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk());

        verify(doctorWithdrawalService).create(eq(USER_ID), eq("withdraw-key"), any());
        verify(doctorWithdrawalService).get(USER_ID, 31L);
    }

    @Test
    void patientAndAdminCannotAccessDoctorWithdrawals() throws Exception {
        mockMvc.perform(get("/doctors/me/withdrawals"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/doctors/me/withdrawals").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/doctors/me/withdrawals").with(as(RoleName.PATIENT))
                        .header("Idempotency-Key", "withdraw-key")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"amount\":25.00,\"cardNumber\":\"6037991234567897\","
                                + "\"iban\":\"IR001234567890123456789012\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/doctors/me/withdrawals").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(doctorWithdrawalService);
    }

    @Test
    void doctorCanReadOwnWalletAndTransactionsThroughReadOnlyEndpoints() throws Exception {
        var wallet = new DoctorWalletResponse(18L, 42L, new java.math.BigDecimal("450000.00"),
                new java.math.BigDecimal("25000.00"), "IRT", "SIMULATED", NOW, NOW);
        var entry = new DoctorWalletTransactionResponse(201L, "APPOINTMENT_EARNING", "CREDIT",
                new java.math.BigDecimal("450000.00"), new java.math.BigDecimal("450000.00"),
                java.math.BigDecimal.ZERO, "IRT", "COMPLETED", "PAYMENT", 51L, 501L, 51L,
                null, NOW, "SIMULATED");
        when(doctorWalletService.getWallet(USER_ID)).thenReturn(wallet);
        when(doctorWalletService.getTransactions(eq(USER_ID), any()))
                .thenReturn(new PageResponse<>(List.of(entry), 0, 20, 1, 1));

        mockMvc.perform(get("/wallet/doctor").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.id").value(18))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.doctorId").value(42))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.balance").value(450000.00));
        mockMvc.perform(get("/wallet/doctor/transactions").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.content[0].transactionType").value("APPOINTMENT_EARNING"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.content[0].status").value("COMPLETED"));

        verify(doctorWalletService).getWallet(USER_ID);
        verify(doctorWalletService).getTransactions(eq(USER_ID), any());
    }

    @Test
    void doctorWalletHasNoClientMutationEndpoints() {
        List<String> writeMappings = Arrays.stream(DoctorWalletController.class.getDeclaredMethods())
                .flatMap(method -> {
                    List<String> found = new java.util.ArrayList<>();
                    if (AnnotatedElementUtils.findMergedAnnotation(method, PostMapping.class) != null) {
                        found.add("PostMapping");
                    }
                    if (AnnotatedElementUtils.findMergedAnnotation(method,
                            org.springframework.web.bind.annotation.PutMapping.class) != null) {
                        found.add("PutMapping");
                    }
                    if (AnnotatedElementUtils.findMergedAnnotation(method,
                            org.springframework.web.bind.annotation.PatchMapping.class) != null) {
                        found.add("PatchMapping");
                    }
                    if (AnnotatedElementUtils.findMergedAnnotation(method,
                            org.springframework.web.bind.annotation.DeleteMapping.class) != null) {
                        found.add("DeleteMapping");
                    }
                    return found.stream();
                })
                .toList();

        assertEquals(List.of(), writeMappings);
    }

    @Test
    void onlyDoctorCanReadDoctorWallet() throws Exception {
        mockMvc.perform(get("/wallet/doctor")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/wallet/doctor/transactions")).andExpect(status().isUnauthorized());
        for (RoleName role : new RoleName[] {RoleName.PATIENT, RoleName.ADMIN}) {
            mockMvc.perform(get("/wallet/doctor").with(as(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/wallet/doctor/transactions").with(as(role)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(doctorWalletService);
    }

    @Test
    void callbackIsPublicButReturnsOnlyGenericAcknowledgement() throws Exception {
        when(paymentService.processCallback(eq(51L), anyMap()))
                .thenReturn(new PaymentCallbackResponse(true, "Payment was approved."));

        mockMvc.perform(get("/payments/callback")
                        .param("paymentId", "51")
                        .param("success", "true")
                        .param("authority", "opaque"))
                .andExpect(status().isOk());

        verify(paymentService).processCallback(eq(51L), anyMap());
    }

    @Test
    void walletRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/wallet").with(csrfToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void doctorCannotAccessWalletOrItsTransactions() throws Exception {
        mockMvc.perform(get("/wallet").with(as(RoleName.DOCTOR)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/wallet/transactions").with(as(RoleName.DOCTOR)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(walletService);
    }

    @Test
    void adminCannotAccessWalletOrItsTransactions() throws Exception {
        mockMvc.perform(get("/wallet").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/wallet/transactions").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(walletService);
    }

    @Test
    void doctorCannotInitiateTopUpsThroughEitherEndpoint() throws Exception {
        mockMvc.perform(post("/wallet/topup").with(as(RoleName.DOCTOR))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"amount\":50000.00,\"description\":\"top-up\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/payments/initiate").with(as(RoleName.DOCTOR))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"amount\":50000.00,\"description\":\"top-up\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(paymentService);
    }

    @Test
    void adminCannotInitiateTopUpsThroughEitherEndpoint() throws Exception {
        mockMvc.perform(post("/wallet/topup").with(as(RoleName.ADMIN))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"amount\":50000.00,\"description\":\"top-up\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/payments/initiate").with(as(RoleName.ADMIN))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"amount\":50000.00,\"description\":\"top-up\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(paymentService);
    }

    @Test
    void patientCanReadWalletAndInitiateTopUps() throws Exception {
        mockMvc.perform(get("/wallet").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/wallet/transactions").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/wallet/topup").with(as(RoleName.PATIENT))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"amount\":50000.00,\"description\":\"top-up\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/payments/initiate").with(as(RoleName.PATIENT))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"amount\":50000.00,\"description\":\"top-up\"}"))
                .andExpect(status().isCreated());

        verify(walletService).getWalletForCurrentUser(USER_ID);
        verify(walletService).getTransactions(eq(USER_ID), any());
        verify(paymentService, org.mockito.Mockito.times(2)).initiate(eq(USER_ID),
                eq(new java.math.BigDecimal("50000.00")), eq("top-up"));
    }

    @Test
    void arbitraryWalletCreditIsNotExposedToAnonymousUsers() throws Exception {
        mockMvc.perform(post("/wallet/credit").with(csrfToken()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(walletService, paymentService);
    }

    @Test
    void walletControllerOnlyExposesTopUpAsAPostOperation() {
        List<String> postPaths = Arrays.stream(WalletController.class.getDeclaredMethods())
                .map(method -> AnnotatedElementUtils.findMergedAnnotation(method, PostMapping.class))
                .filter(java.util.Objects::nonNull)
                .flatMap(mapping -> Arrays.stream(mapping.path().length == 0
                        ? mapping.value() : mapping.path()))
                .toList();

        assertEquals(List.of("/topup"), postPaths);
    }

    @Test
    void doctorCannotAccessPatientRefundHistory() throws Exception {
        mockMvc.perform(get("/payments/51/refunds").with(as(RoleName.DOCTOR)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(refundQueryService);
    }

    @Test
    void patientRefundEndpointSerializesPendingAndProcessingAsDistinctStates() throws Exception {
        var pending = new PageResponse<>(List.of(new PatientRefundResponse(101L, 51L,
                new java.math.BigDecimal("12.50"), "IRT", ir.ArkByte.hamyar.payment.domain.RefundStatus.PENDING,
                null, "بازپرداخت در صف پردازش قرار دارد.", NOW, NOW, null)), 0, 20, 1, 1);
        var processing = new PageResponse<>(List.of(new PatientRefundResponse(101L, 51L,
                new java.math.BigDecimal("12.50"), "IRT", ir.ArkByte.hamyar.payment.domain.RefundStatus.PROCESSING,
                null, "بازپرداخت در حال پردازش است.", NOW, NOW, null)), 0, 20, 1, 1);
        when(refundQueryService.forPayment(eq(51L), eq(USER_ID), eq(RoleName.PATIENT), any()))
                .thenReturn(pending, processing);

        mockMvc.perform(get("/payments/51/refunds").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.content[0].status").value("PENDING"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.content[0].statusMessage").value("بازپرداخت در صف پردازش قرار دارد."));
        mockMvc.perform(get("/payments/51/refunds").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.content[0].status").value("PROCESSING"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.content[0].statusMessage").value("بازپرداخت در حال پردازش است."));
    }

    @Test
    void patientTransactionHistoryIsPatientOnlyAndReturnsMergedEntries() throws Exception {
        var entry = new ir.ArkByte.hamyar.payment.api.dto.PatientFinancialTransactionResponse(
                "APPOINTMENT_REFUND", 71L, 51L, 501L, 71L, new java.math.BigDecimal("25200.00"),
                new java.math.BigDecimal("28000.00"), "IRT", "PENDING",
                "بازپرداخت در صف پردازش قرار دارد.", null, "GATEWAY",
                new java.math.BigDecimal("25000.00"), new java.math.BigDecimal("3000.00"),
                new java.math.BigDecimal("12.00"), new java.math.BigDecimal("2800.00"),
                NOW, null, "بازپرداخت لغو نوبت #501");
        when(transactionHistoryService.history(eq(USER_ID), any()))
                .thenReturn(new PageResponse<>(List.of(entry), 0, 20, 1, 1));

        mockMvc.perform(get("/payments/me/transactions").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.content[0].entryType").value("APPOINTMENT_REFUND"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.content[0].status").value("PENDING"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.content[0].refundDestination").value("GATEWAY"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.content[0].cancellationPenaltyAmount").value(2800.00));
        mockMvc.perform(get("/payments/me/transactions").with(as(RoleName.DOCTOR)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/payments/me/transactions").with(as(RoleName.ADMIN)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/payments/me/transactions"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void patientCannotAccessAdminPaymentList() throws Exception {
        mockMvc.perform(get("/admin/payments").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden());
    }

    @Test
    void patientCannotManuallyApprovePayment() throws Exception {
        mockMvc.perform(post("/payments/51/approve").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyPatientsCanInitiateAppointmentPayments() throws Exception {
        mockMvc.perform(post("/payments/appointments/501/initiate").with(as(RoleName.DOCTOR)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(paymentService);
    }

    @Test
    void onlyPatientsCanPayAppointmentsFromTheWallet() throws Exception {
        mockMvc.perform(post("/payments/appointments/501/wallet").with(as(RoleName.DOCTOR)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(paymentService);
    }

    @Test
    void patientWalletPaymentEndpointAcceptsNoClientAmount() throws Exception {
        mockMvc.perform(post("/payments/appointments/501/wallet").with(as(RoleName.PATIENT))
                        .with(csrfToken()).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1,\"commissionRate\":0}"))
                .andExpect(status().isOk());
        verify(paymentService).payAppointmentFromWallet(USER_ID, 501L);
    }

    @Test
    void patientCannotReadHamyarPlatformFinancialSummary() throws Exception {
        mockMvc.perform(get("/financial/admin/platform/summary").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(financialQueryService);
    }

    @Test
    void doctorCannotReadHamyarPlatformLedger() throws Exception {
        mockMvc.perform(get("/financial/admin/platform/ledger").with(as(RoleName.DOCTOR)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(financialQueryService);
    }

    @Test
    void adminCanReadAndCreateCommissionPolicyVersions() throws Exception {
        CommissionPolicyResponse response = new CommissionPolicyResponse(4L, 2L,
                new java.math.BigDecimal("10.00"), true, NOW);
        when(commissionPolicyService.current(USER_ID)).thenReturn(response);
        when(commissionPolicyService.createAndActivate(eq(USER_ID), any())).thenReturn(response);

        mockMvc.perform(get("/financial/admin/commission-policy").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.version").value(2))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.rate").value(10.00));
        mockMvc.perform(post("/financial/admin/commission-policy").with(as(RoleName.ADMIN))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"rate\":\"10.00\"}"))
                .andExpect(status().isCreated())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.active").value(true));

        verify(commissionPolicyService).current(USER_ID);
        verify(commissionPolicyService).createAndActivate(eq(USER_ID), any());
    }

    @Test
    void patientAndDoctorCannotReadOrCreateCommissionPolicy() throws Exception {
        for (RoleName role : new RoleName[] {RoleName.PATIENT, RoleName.DOCTOR}) {
            mockMvc.perform(get("/financial/admin/commission-policy").with(as(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/financial/admin/commission-policy").with(as(role))
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("{\"rate\":\"10.00\"}"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(commissionPolicyService);
    }

    @Test
    void adminPaymentMutationRequiresCsrfToken() throws Exception {
        org.mockito.Mockito.when(accessTokenIssuer.verify(eq(TOKEN), any()))
                .thenReturn(Optional.of(new JwtAccessTokenIssuer.TokenClaims(USER_ID, RoleName.ADMIN,
                        NOW.plusSeconds(900))));

        mockMvc.perform(post("/payments/51/approve")
                        .header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isForbidden());
    }
}
