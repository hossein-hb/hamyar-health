package ir.ArkByte.hamyar.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.appointment.api.AppointmentController;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPaymentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceMethod;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SlotTimeResponse;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract of the appointment lifecycle (3.5.1-3.5.8). */
@WebMvcTest(AppointmentController.class)
class AppointmentControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AppointmentService appointmentService;

    private BookAppointmentResponse booked() {
        return new BookAppointmentResponse(501L, AppointmentStatus.PENDING_PAYMENT, ConsultationType.VIRTUAL,
                new DoctorSummaryResponse(12L, "دکتر مریم احمدی", new SpecialtyResponse(3, "Cardiology")),
                Instant.parse("2026-11-12T09:00:00Z"), Instant.parse("2026-11-12T09:30:00Z"),
                false, null, List.of(), new BigDecimal("400000"), "IRT",
                Instant.parse("2026-11-12T09:15:00Z"));
    }

    @Test
    @DisplayName("3.5.2 booking returns 201 with a Location header")
    void bookingReturnsCreatedWithLocation() throws Exception {
        when(appointmentService.book(eq(USER_ID), any())).thenReturn(booked());

        mockMvc.perform(post("/appointments").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"doctorId":12,"slotId":345,"sessionType":"VIRTUAL","reason":"  درد زانو  "}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/appointments/501"))
                .andExpect(jsonPath("$.id").value(501))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.reminderIds").isEmpty())
                .andExpect(jsonPath("$.priceAmount").value(400000))
                .andExpect(jsonPath("$.priceCurrency").value("IRT"))
                .andExpect(jsonPath("$.paymentExpiresAt").value("2026-11-12T09:15:00Z"));

        ArgumentCaptor<BookAppointmentRequest> request =
                ArgumentCaptor.forClass(BookAppointmentRequest.class);
        verify(appointmentService).book(eq(USER_ID), request.capture());
        org.junit.jupiter.api.Assertions.assertEquals("  درد زانو  ", request.getValue().reason());
    }

    @Test
    @DisplayName("3.5.2 a reason over 500 characters is 422 VAL-010")
    void bookingRejectsOverlongReason() throws Exception {
        mockMvc.perform(post("/appointments").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctorId\":12,\"slotId\":345,\"sessionType\":\"VIRTUAL\",\"reason\":\""
                                + "a".repeat(501) + "\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"));
    }

    @Test
    @DisplayName("3.5.2 a whitespace-only overlong reason is accepted and normalized by the service")
    void bookingAcceptsOverlongWhitespaceReason() throws Exception {
        when(appointmentService.book(eq(USER_ID), any())).thenReturn(booked());

        mockMvc.perform(post("/appointments").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctorId\":12,\"slotId\":345,\"sessionType\":\"VIRTUAL\",\"reason\":\""
                                + " ".repeat(501) + "\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("3.5.2 booking still returns 201 with existing callers")
    void legacyBookingPayloadStillWorks() throws Exception {
        when(appointmentService.book(eq(USER_ID), any())).thenReturn(booked());

        mockMvc.perform(post("/appointments").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"doctorId":12,"slotId":345,"sessionType":"VIRTUAL"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/appointments/501"))
                .andExpect(jsonPath("$.id").value(501))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.reminderIds").isEmpty())
                .andExpect(jsonPath("$.priceAmount").value(400000))
                .andExpect(jsonPath("$.priceCurrency").value("IRT"))
                .andExpect(jsonPath("$.paymentExpiresAt").value("2026-11-12T09:15:00Z"));
    }

    @Test
    @DisplayName("3.5.4 detail includes updatedAt and safe payment summary")
    void detailReturnsUpdatedAtAndSafePaymentSummary() throws Exception {
        Instant paidAt = Instant.parse("2026-11-12T08:05:00Z");
        AppointmentResponse response = new AppointmentResponse(501L,
                AppointmentStatus.CONFIRMED,
                new DoctorSummaryResponse(12L, "دکتر مریم احمدی", new SpecialtyResponse(3, "Cardiology")),
                null,
                Instant.parse("2026-11-12T09:00:00Z"),
                Instant.parse("2026-11-12T09:30:00Z"),
                ConsultationType.VIRTUAL,
                "درد زانو",
                false,
                null,
                null,
                null,
                null,
                Instant.parse("2026-11-09T12:20:00Z"),
                Instant.parse("2026-11-10T12:20:00Z"),
                List.of(),
                new BigDecimal("400000"),
                "IRT",
                null,
                new AppointmentPaymentSummaryResponse(PaymentStatus.APPROVED,
                        new BigDecimal("400000.00"), "IRT", paidAt,
                        new BigDecimal("380000.00"), new BigDecimal("20000.00"),
                        new BigDecimal("5.26")));
        when(appointmentService.get(eq(USER_ID), eq(501L))).thenReturn(response);

        mockMvc.perform(get("/appointments/501").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(501))
                .andExpect(jsonPath("$.reason").value("درد زانو"))
                .andExpect(jsonPath("$.updatedAt").value("2026-11-10T12:20:00Z"))
                .andExpect(jsonPath("$.payment.status").value("APPROVED"))
                .andExpect(jsonPath("$.payment.amount").value(400000.00))
                .andExpect(jsonPath("$.payment.doctorAllocationAmount").value(380000.00))
                .andExpect(jsonPath("$.payment.hamyarCommissionAmount").value(20000.00))
                .andExpect(jsonPath("$.payment.commissionRate").value(5.26))
                .andExpect(jsonPath("$.payment.currency").value("IRT"))
                .andExpect(jsonPath("$.payment.paidAt").value("2026-11-12T08:05:00Z"))
                .andExpect(jsonPath("$.payment.gateway").doesNotExist())
                .andExpect(jsonPath("$.payment.gatewayReference").doesNotExist());
    }

    @Test
    @DisplayName("3.5.1 preview includes the price snapshot and payment timeout")
    void previewReturnsPaymentTimeoutAndPrice() throws Exception {
        when(appointmentService.preview(eq(USER_ID), any())).thenReturn(new AppointmentPreviewResponse(
                new DoctorSummaryResponse(12L, "دکتر مریم احمدی", new SpecialtyResponse(3, "Cardiology")),
                new SlotTimeResponse(345L, Instant.parse("2026-11-12T09:00:00Z"),
                        Instant.parse("2026-11-12T09:30:00Z")),
                ConsultationType.VIRTUAL,
                new AttendanceResponse(AttendanceMethod.VIDEO, null,
                        Instant.parse("2026-11-12T08:45:00Z")),
                false, 60, new BigDecimal("400000"), "IRT", 15));

        mockMvc.perform(post("/appointments/preview").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctorId\":12,\"slotId\":345,\"sessionType\":\"VIRTUAL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priceAmount").value(400000))
                .andExpect(jsonPath("$.priceCurrency").value("IRT"))
                .andExpect(jsonPath("$.paymentTimeoutMinutes").value(15));
    }

    @Test
    @DisplayName("3.5.2 a taken slot maps to 409 BIZ-002")
    void bookingConflictIsMapped() throws Exception {
        when(appointmentService.book(eq(USER_ID), any())).thenThrow(ConflictException.slotTaken());

        mockMvc.perform(post("/appointments").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctorId\":12,\"slotId\":345,\"sessionType\":\"VIRTUAL\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BIZ-002"));
    }

    @Test
    @DisplayName("3.5.2 an incomplete body is 422 VAL-010")
    void bookingRequiresIds() throws Exception {
        mockMvc.perform(post("/appointments").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"));
    }

    @Test
    @DisplayName("3.5.6 cancelling returns the updated appointment")
    void cancellationIsServed() throws Exception {
        when(appointmentService.cancel(eq(USER_ID), eq(501L), any())).thenReturn(null);

        mockMvc.perform(patch("/appointments/501/cancel").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"سفر\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("3.5.6 the assigned doctor may use ordinary cancellation")
    void doctorCanReachOrdinaryCancellation() throws Exception {
        when(appointmentService.cancel(eq(USER_ID), eq(501L), any())).thenReturn(null);

        mockMvc.perform(patch("/appointments/501/cancel").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"doctor cancellation\"}"))
                .andExpect(status().isOk());

        verify(appointmentService).cancel(eq(USER_ID), eq(501L), any());
    }

    @Test
    @DisplayName("ADMIN cannot use ordinary cancellation")
    void adminCannotUseOrdinaryCancellation() throws Exception {
        mockMvc.perform(patch("/appointments/501/cancel").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("an anonymous cancellation request is 401 AUTH-002")
    void anonymousCannotCancel() throws Exception {
        mockMvc.perform(patch("/appointments/501/cancel").with(csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("ADMIN retains the dedicated cancellation endpoint")
    void adminCancellationUsesDedicatedEndpoint() throws Exception {
        when(appointmentService.cancelByAdmin(eq(USER_ID), eq(501L), any())).thenReturn(null);

        mockMvc.perform(patch("/appointments/admin/501/cancel").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"platform cancellation\"}"))
                .andExpect(status().isOk());

        verify(appointmentService).cancelByAdmin(eq(USER_ID), eq(501L), eq("platform cancellation"));
    }

    @Test
    @DisplayName("ADMIN may cancel without a reason")
    void adminCancellationBodyIsOptional() throws Exception {
        when(appointmentService.cancelByAdmin(eq(USER_ID), eq(501L), isNull())).thenReturn(null);

        mockMvc.perform(patch("/appointments/admin/501/cancel").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk());

        verify(appointmentService).cancelByAdmin(USER_ID, 501L, null);
    }

    @Test
    @DisplayName("an admin cancellation reason over 255 characters is 422 VAL-010")
    void adminCancellationReasonIsBounded() throws Exception {
        mockMvc.perform(patch("/appointments/admin/501/cancel").with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"" + "a".repeat(256) + "\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"));
    }

    @Test
    @DisplayName("PATIENT and DOCTOR cannot use the admin cancellation endpoint")
    void nonAdminCannotUseAdminCancellation() throws Exception {
        for (RoleName role : new RoleName[] {RoleName.PATIENT, RoleName.DOCTOR}) {
            mockMvc.perform(patch("/appointments/admin/501/cancel").with(as(role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\":\"not allowed\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AUTH-011"));
        }
    }

    @Test
    @DisplayName("emergency cancellation exemption is ADMIN-only")
    void emergencyExemptionIsAdminOnly() throws Exception {
        mockMvc.perform(patch("/appointments/admin/501/emergency-exemption")
                        .with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Emergency review\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("emergency exemption reason is required and bounded")
    void emergencyExemptionRequiresValidReason() throws Exception {
        mockMvc.perform(patch("/appointments/admin/501/emergency-exemption")
                        .with(as(RoleName.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\" \"}"))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    @DisplayName("3.5.7 completing a visit is DOCTOR-only: a patient gets 403 AUTH-011")
    void completeIsDoctorOnly() throws Exception {
        mockMvc.perform(patch("/appointments/501/complete").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("3.5.3 an anonymous list request is 401 AUTH-002")
    void listRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/appointments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("3.5.3 the default list page is newest reservation first: createdAt DESC, id DESC")
    void listDefaultsToNewestReservationFirst() throws Exception {
        when(appointmentService.listOwn(eq(USER_ID), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/appointments").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(appointmentService).listOwn(eq(USER_ID), isNull(), isNull(), isNull(), captor.capture());
        Pageable pageable = captor.getValue();
        assertEquals(0, pageable.getPageNumber());
        assertEquals(20, pageable.getPageSize());
        assertEquals(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")), pageable.getSort());
    }

    @Test
    @DisplayName("3.5.3 list keeps pagination and forwards the filters")
    void listForwardsFiltersAndPage() throws Exception {
        Instant from = Instant.parse("2026-11-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-01T00:00:00Z");
        when(appointmentService.listOwn(eq(USER_ID), eq(List.of(AppointmentStatus.CONFIRMED)),
                eq(from), eq(to), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 1, 5, 0, 0));

        mockMvc.perform(get("/appointments").with(as(RoleName.PATIENT))
                        .param("status", "CONFIRMED")
                        .param("from", from.toString())
                        .param("to", to.toString())
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(appointmentService).listOwn(eq(USER_ID), eq(List.of(AppointmentStatus.CONFIRMED)),
                eq(from), eq(to), captor.capture());
        assertEquals(1, captor.getValue().getPageNumber());
        assertEquals(5, captor.getValue().getPageSize());
        assertEquals(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")),
                captor.getValue().getSort());
    }

    @Test
    @DisplayName("3.5.3 an explicit sort still overrides the default")
    void explicitSortOverridesDefault() throws Exception {
        when(appointmentService.listOwn(eq(USER_ID), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/appointments").with(as(RoleName.PATIENT))
                        .param("sort", "startAt,desc"))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(appointmentService).listOwn(eq(USER_ID), isNull(), isNull(), isNull(), captor.capture());
        assertEquals(Sort.by(Sort.Order.desc("startAt")), captor.getValue().getSort());
    }

    @Test
    @DisplayName("3.5.3 a sort field outside the whitelist is 400 VAL-001")
    void invalidSortFieldIsRejected() throws Exception {
        mockMvc.perform(get("/appointments").with(as(RoleName.PATIENT))
                        .param("sort", "nonsense"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VAL-001"));
    }
}
