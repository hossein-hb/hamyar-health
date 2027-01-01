package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.AdminRefundRequestController;
import ir.ArkByte.hamyar.payment.api.RefundRequestController;
import ir.ArkByte.hamyar.payment.api.dto.AdminRefundRequestDetailResponse;
import ir.ArkByte.hamyar.payment.api.dto.AdminRefundRequestResponse;
import ir.ArkByte.hamyar.payment.api.dto.PatientRefundRequestResponse;
import ir.ArkByte.hamyar.payment.api.dto.RefundRequestEventResponse;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.domain.RefundRequestStatus;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import ir.ArkByte.hamyar.payment.service.RefundRequestService;
import ir.ArkByte.hamyar.user.domain.RoleName;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({RefundRequestController.class, AdminRefundRequestController.class})
class RefundRequestControllerTest extends WebMvcTestSupport {

    private static final Instant REQUEST_TIME = Instant.parse("2027-01-01T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RefundRequestService refundRequestService;

    @Test
    @DisplayName("patient creates a refund request with Idempotency-Key and receives pending status")
    void patientCreatesRefundRequest() throws Exception {
        when(refundRequestService.create(eq(USER_ID), eq(501L), eq(new BigDecimal("100000.00")),
                eq("دلیل درخواست"), eq("key-1"))).thenReturn(patientResponse());

        mockMvc.perform(post("/payments/501/refund-requests").with(as(RoleName.PATIENT))
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":100000.00,\"reason\":\"دلیل درخواست\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(801))
                .andExpect(jsonPath("$.paymentId").value(501))
                .andExpect(jsonPath("$.appointmentId").value(601))
                .andExpect(jsonPath("$.status").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.statusMessage").isNotEmpty());

        verify(refundRequestService).create(USER_ID, 501L, new BigDecimal("100000.00"),
                "دلیل درخواست", "key-1");
    }

    @Test
    @DisplayName("missing Idempotency-Key is rejected by the service as 422")
    void missingIdempotencyKeyIsUnprocessable() throws Exception {
        when(refundRequestService.create(eq(USER_ID), eq(501L), eq(new BigDecimal("100000.00")),
                eq("دلیل"), isNull())).thenThrow(
                new BusinessRuleViolationException("هدر Idempotency-Key الزامی است"));

        mockMvc.perform(post("/payments/501/refund-requests").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":100000.00,\"reason\":\"دلیل\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BIZ-010"));
    }

    @Test
    @DisplayName("only patients may create or list their refund requests")
    void patientEndpointsArePatientOnly() throws Exception {
        for (RoleName role : new RoleName[] {RoleName.ADMIN, RoleName.DOCTOR}) {
            mockMvc.perform(post("/payments/501/refund-requests").with(as(role))
                            .header("Idempotency-Key", "key-1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"amount\":100000.00,\"reason\":\"دلیل\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/payments/me/refund-requests").with(as(role)))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/payments/me/refund-requests"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(refundRequestService);
    }

    @Test
    @DisplayName("patient lists own refund requests")
    void patientListsOwnRequests() throws Exception {
        when(refundRequestService.listPatient(eq(USER_ID), isNull(), any()))
                .thenReturn(new PageResponse<>(List.of(patientResponse()), 0, 20, 1, 1));

        mockMvc.perform(get("/payments/me/refund-requests").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(801))
                .andExpect(jsonPath("$.content[0].status").value("PENDING_REVIEW"));
    }

    @Test
    @DisplayName("admin can list, inspect, approve, reject and manually complete refund requests")
    void adminReviewEndpointsWork() throws Exception {
        when(refundRequestService.listAdmin(isNull(), any()))
                .thenReturn(new PageResponse<>(List.of(adminResponse()), 0, 20, 1, 1));
        when(refundRequestService.detailAdmin(801L)).thenReturn(new AdminRefundRequestDetailResponse(
                adminResponse(), List.of(new RefundRequestEventResponse(1L, null,
                        RefundRequestStatus.PENDING_REVIEW, 10L, "PATIENT:10", "دلیل", "{}",
                        REQUEST_TIME))));
        when(refundRequestService.approve(USER_ID, 801L, "تأیید")).thenReturn(adminResponse());
        when(refundRequestService.reject(USER_ID, 801L, "رد")).thenReturn(adminResponse());
        when(refundRequestService.completeManual(USER_ID, 801L, "BANK-REF-1", "واریز شد"))
                .thenReturn(adminResponse());

        mockMvc.perform(get("/admin/refund-requests").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].paymentId").value(501))
                .andExpect(jsonPath("$.content[0].requesterName").value("سارا محمدی"))
                .andExpect(jsonPath("$.content[0].refundableAmount").value(400000.00));

        mockMvc.perform(get("/admin/refund-requests/801").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.request.id").value(801))
                .andExpect(jsonPath("$.events[0].toStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.events[0].actorLabel").value("PATIENT:10"));

        mockMvc.perform(post("/admin/refund-requests/801/approve").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"تأیید\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(801));

        mockMvc.perform(post("/admin/refund-requests/801/reject").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"رد\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/admin/refund-requests/801/complete-manual").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reference\":\"BANK-REF-1\",\"note\":\"واریز شد\"}"))
                .andExpect(status().isOk());

        verify(refundRequestService).listAdmin(isNull(), any());
        verify(refundRequestService).detailAdmin(801L);
        verify(refundRequestService).approve(USER_ID, 801L, "تأیید");
        verify(refundRequestService).reject(USER_ID, 801L, "رد");
        verify(refundRequestService).completeManual(USER_ID, 801L, "BANK-REF-1", "واریز شد");
    }

    @Test
    @DisplayName("admin decision endpoints require ADMIN and a non-blank reason")
    void adminEndpointsRequireAdminRoleAndReasonValidation() throws Exception {
        mockMvc.perform(get("/admin/refund-requests"))
                .andExpect(status().isUnauthorized());
        for (RoleName role : new RoleName[] {RoleName.PATIENT, RoleName.DOCTOR}) {
            mockMvc.perform(get("/admin/refund-requests").with(as(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/admin/refund-requests/801/approve").with(as(role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\":\"تأیید\"}"))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/admin/refund-requests/801/reject").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VAL-010"));
        mockMvc.perform(post("/admin/refund-requests/801/complete-manual").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reference\":\"\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VAL-010"));
        verifyNoInteractions(refundRequestService);
    }

    private PatientRefundRequestResponse patientResponse() {
        return new PatientRefundRequestResponse(801L, 501L, 601L,
                new BigDecimal("100000.00"), "IRT", "دلیل درخواست",
                RefundRequestStatus.PENDING_REVIEW,
                RefundRequestService.statusMessage(RefundRequestStatus.PENDING_REVIEW, null),
                null, null, null, null, null, REQUEST_TIME, REQUEST_TIME, null);
    }

    private AdminRefundRequestResponse adminResponse() {
        return new AdminRefundRequestResponse(
                801L, 501L, 601L, 10L, "سارا محمدی", "sara@example.com",
                new BigDecimal("100000.00"), "IRT", "دلیل درخواست",
                RefundRequestStatus.PENDING_REVIEW,
                RefundRequestService.statusMessage(RefundRequestStatus.PENDING_REVIEW, null),
                null, null, null, null, null, null, null, null, null, null, null,
                PaymentStatus.APPROVED, PaymentPurpose.APPOINTMENT,
                PaymentFundingSource.GATEWAY, new BigDecimal("400000.00"),
                new BigDecimal("400000.00"), new BigDecimal("0.00"), new BigDecimal("0.00"),
                new BigDecimal("400000.00"), "MOCK", "REF-1", AppointmentStatus.CONFIRMED,
                33L, "دکتر مریم احمدی", REQUEST_TIME, REQUEST_TIME, null);
    }
}
