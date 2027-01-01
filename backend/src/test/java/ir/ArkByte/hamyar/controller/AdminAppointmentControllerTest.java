package ir.ArkByte.hamyar.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.admin.api.AdminAppointmentController;
import ir.ArkByte.hamyar.admin.service.AdminAppointmentService;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.PatientSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract of the administrator appointment list. */
@WebMvcTest(AdminAppointmentController.class)
class AdminAppointmentControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminAppointmentService adminAppointmentService;

    private AppointmentSummaryResponse summary() {
        return new AppointmentSummaryResponse(501L, AppointmentStatus.CONFIRMED,
                ConsultationType.VIRTUAL,
                new DoctorSummaryResponse(12L, "دکتر مریم احمدی",
                        new SpecialtyResponse(3, "Cardiology")),
                new PatientSummaryResponse(41L, "سارا محمدی"),
                Instant.parse("2026-11-12T09:00:00Z"), Instant.parse("2026-11-12T09:30:00Z"),
                new BigDecimal("400000"), "IRT", null);
    }

    private AppointmentResponse detail() {
        return new AppointmentResponse(501L, AppointmentStatus.CONFIRMED,
                new DoctorSummaryResponse(12L, "دکتر مریم احمدی",
                        new SpecialtyResponse(3, "Cardiology")),
                new PatientSummaryResponse(41L, "سارا محمدی"),
                Instant.parse("2026-11-12T09:00:00Z"), Instant.parse("2026-11-12T09:30:00Z"),
                ConsultationType.VIRTUAL, "درد زانو", true, null, null, null, null,
                Instant.parse("2026-11-09T12:20:00Z"), null, List.of(61L),
                new BigDecimal("400000"), "IRT", null, null);
    }

    @Test
    @DisplayName("an admin receives the appointment detail with the patient block")
    void detailIsServedToAdmin() throws Exception {
        when(adminAppointmentService.detail(501L)).thenReturn(detail());

        mockMvc.perform(get("/admin/appointments/501").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(501))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.patient.name").value("سارا محمدی"))
                .andExpect(jsonPath("$.doctor.name").value("دکتر مریم احمدی"))
                .andExpect(jsonPath("$.reason").value("درد زانو"))
                .andExpect(jsonPath("$.reminderIds[0]").value(61));
    }

    @Test
    @DisplayName("a missing appointment detail gives 404 RES-001")
    void detailMissingIsNotFound() throws Exception {
        when(adminAppointmentService.detail(999L))
                .thenThrow(new ResourceNotFoundException("نوبت یافت نشد"));

        mockMvc.perform(get("/admin/appointments/999").with(as(RoleName.ADMIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("a patient or a doctor cannot read the appointment detail")
    void detailRejectsNonAdmin() throws Exception {
        for (RoleName role : new RoleName[] {RoleName.PATIENT, RoleName.DOCTOR}) {
            mockMvc.perform(get("/admin/appointments/501").with(as(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AUTH-011"));
        }
    }

    @Test
    @DisplayName("an admin receives one page of appointments with the patient summary")
    void listIsServedToAdmin() throws Exception {
        when(adminAppointmentService.list(isNull(), isNull(), isNull(), isNull(), isNull(),
                any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(summary()), 0, 20, 1, 1));

        mockMvc.perform(get("/admin/appointments").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(501))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].patient.name").value("سارا محمدی"))
                .andExpect(jsonPath("$.content[0].doctor.name").value("دکتر مریم احمدی"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    @DisplayName("the default page is newest reservation first: createdAt DESC, id DESC")
    void listDefaultsToNewestReservationFirst() throws Exception {
        when(adminAppointmentService.list(isNull(), isNull(), isNull(), isNull(), isNull(),
                any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/admin/appointments").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(adminAppointmentService).list(isNull(), isNull(), isNull(), isNull(), isNull(),
                captor.capture());
        Pageable pageable = captor.getValue();
        assertEquals(0, pageable.getPageNumber());
        assertEquals(20, pageable.getPageSize());
        assertEquals(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")),
                pageable.getSort());
    }

    @Test
    @DisplayName("the list forwards repeated status, date window, ids and page")
    void listForwardsFiltersAndPage() throws Exception {
        Instant from = Instant.parse("2026-11-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-01T00:00:00Z");
        when(adminAppointmentService.list(
                eq(List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED)),
                eq(from), eq(to), eq(41L), eq(12L), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 1, 5, 0, 0));

        mockMvc.perform(get("/admin/appointments").with(as(RoleName.ADMIN))
                        .param("status", "CONFIRMED")
                        .param("status", "CANCELLED")
                        .param("from", from.toString())
                        .param("to", to.toString())
                        .param("patientId", "41")
                        .param("doctorId", "12")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(adminAppointmentService).list(
                eq(List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED)),
                eq(from), eq(to), eq(41L), eq(12L), captor.capture());
        assertEquals(1, captor.getValue().getPageNumber());
        assertEquals(5, captor.getValue().getPageSize());
    }

    @Test
    @DisplayName("a patient or a doctor gets 403 AUTH-011")
    void listRejectsNonAdmin() throws Exception {
        for (RoleName role : new RoleName[] {RoleName.PATIENT, RoleName.DOCTOR}) {
            mockMvc.perform(get("/admin/appointments").with(as(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AUTH-011"));
        }
    }

    @Test
    @DisplayName("an anonymous request is 401 AUTH-002")
    void listRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/admin/appointments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("a sort field outside the whitelist is 400 VAL-001")
    void invalidSortFieldIsRejected() throws Exception {
        mockMvc.perform(get("/admin/appointments").with(as(RoleName.ADMIN))
                        .param("sort", "nonsense"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VAL-001"));
    }
}
