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
import ir.ArkByte.hamyar.payment.api.PaymentController;
import ir.ArkByte.hamyar.payment.api.dto.PatientRefundResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentCallbackResponse;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.service.PaymentService;
import ir.ArkByte.hamyar.payment.service.CommissionPolicyService;
import ir.ArkByte.hamyar.payment.service.FinancialQueryService;
import ir.ArkByte.hamyar.payment.service.RefundQueryService;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.wallet.api.WalletController;
import ir.ArkByte.hamyar.wallet.service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.PostMapping;

@WebMvcTest({WalletController.class, PaymentController.class, AdminPaymentController.class,
        FinancialController.class})
class WalletPaymentSecurityTest extends WebMvcTestSupport {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private WalletService walletService;
    @MockitoBean private PaymentService paymentService;
    @MockitoBean private RefundQueryService refundQueryService;
    @MockitoBean private CommissionPolicyService commissionPolicyService;
    @MockitoBean private FinancialQueryService financialQueryService;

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
    void adminPaymentMutationRequiresCsrfToken() throws Exception {
        org.mockito.Mockito.when(accessTokenIssuer.verify(eq(TOKEN), any()))
                .thenReturn(Optional.of(new JwtAccessTokenIssuer.TokenClaims(USER_ID, RoleName.ADMIN,
                        NOW.plusSeconds(900))));

        mockMvc.perform(post("/payments/51/approve")
                        .header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isForbidden());
    }
}
