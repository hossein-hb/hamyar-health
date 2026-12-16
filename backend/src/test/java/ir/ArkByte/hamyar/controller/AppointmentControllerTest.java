package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.appointment.api.AppointmentController;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceMethod;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SlotTimeResponse;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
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
}
