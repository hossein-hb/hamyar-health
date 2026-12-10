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
import ir.ArkByte.hamyar.payment.api.PaymentController;
import ir.ArkByte.hamyar.payment.api.dto.PaymentCallbackResponse;
import ir.ArkByte.hamyar.payment.service.PaymentService;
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

@WebMvcTest({WalletController.class, PaymentController.class, AdminPaymentController.class})
class WalletPaymentSecurityTest extends WebMvcTestSupport {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private WalletService walletService;
    @MockitoBean private PaymentService paymentService;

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
    void adminPaymentMutationRequiresCsrfToken() throws Exception {
        org.mockito.Mockito.when(accessTokenIssuer.verify(eq(TOKEN), any()))
                .thenReturn(Optional.of(new JwtAccessTokenIssuer.TokenClaims(USER_ID, RoleName.ADMIN,
                        NOW.plusSeconds(900))));

        mockMvc.perform(post("/payments/51/approve")
                        .header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isForbidden());
    }
}
