package ir.ArkByte.hamyar.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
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

import ir.ArkByte.hamyar.appointment.api.ReviewController;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.appointment.service.ReviewService;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.DoctorController;
import ir.ArkByte.hamyar.doctor.api.SpecialtyController;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorNearbyParams;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorPricingRequest;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorPricingResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorProfileResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.doctor.service.DoctorService;
import ir.ArkByte.hamyar.doctor.service.SpecialtyService;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract of discovery (3.4.1-3.4.3, 3.4.7) and the public review list (4.3.3). */
@WebMvcTest({DoctorController.class, SpecialtyController.class, ReviewController.class})
class DoctorControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DoctorService doctorService;

    @MockitoBean
    private SpecialtyService specialtyService;

    @MockitoBean
    private ReviewService reviewService;

    @MockitoBean
    private AppointmentService appointmentService;

    private DoctorProfileResponse profile() {
        return new DoctorProfileResponse(12L, "دکتر مریم احمدی",
                new SpecialtyResponse(3, "Cardiology"), "bio", "Tehran", null, null, true, null,
                null, null, new BigDecimal("500000"), new BigDecimal("400000"), "IRT");
    }

    private DoctorPricingResponse pricing() {
        return new DoctorPricingResponse(12L, new BigDecimal("500000"), new BigDecimal("400000"),
                "IRT", new BigDecimal("10000"), new BigDecimal("10000000"));
    }

    @Test
    @DisplayName("3.4.1 the specialty list is public")
    void specialtiesArePublic() throws Exception {
        when(specialtyService.list()).thenReturn(List.of(new SpecialtyResponse(3, "Cardiology")));

        mockMvc.perform(get("/specialties"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Cardiology"));
    }

    @Test
    @DisplayName("3.4.2 doctor search is public and returns the page envelope")
    void searchIsPublic() throws Exception {
        when(doctorService.search(any(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(profile()), 0, 20, 1, 1));

        mockMvc.perform(get("/doctors").param("specialtyId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("دکتر مریم احمدی"))
                .andExpect(jsonPath("$.content[0].inPersonFee").value(500000))
                .andExpect(jsonPath("$.content[0].virtualFee").value(400000))
                .andExpect(jsonPath("$.content[0].currency").value("IRT"));
    }

    @Test
    @DisplayName("3.4.6 nearby is public, returns the page envelope and forwards the default pageable")
    void nearbyIsPagedAndPublic() throws Exception {
        when(doctorService.nearby(any(DoctorNearbyParams.class), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(profile()), 0, 20, 1, 1));

        mockMvc.perform(get("/doctors/nearby")
                        .param("lat", "35.7")
                        .param("lng", "51.4")
                        .param("radiusKm", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(12))
                .andExpect(jsonPath("$.content[0].name").value("دکتر مریم احمدی"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        ArgumentCaptor<DoctorNearbyParams> params = ArgumentCaptor.forClass(DoctorNearbyParams.class);
        verify(doctorService).nearby(params.capture(), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(20, pageable.getValue().getPageSize());
        assertEquals(Sort.by(Sort.Order.desc("createdAt")), pageable.getValue().getSort());
        assertEquals(0, new BigDecimal("35.7").compareTo(params.getValue().lat()));
        assertEquals(0, new BigDecimal("51.4").compareTo(params.getValue().lng()));
        assertEquals(10, params.getValue().radiusKm());
    }

    @Test
    @DisplayName("3.4.6 nearby forwards explicit page and size")
    void nearbyForwardsExplicitPageAndSize() throws Exception {
        when(doctorService.nearby(any(DoctorNearbyParams.class), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(profile()), 1, 5, 7, 2));

        mockMvc.perform(get("/doctors/nearby")
                        .param("lat", "35.7")
                        .param("lng", "51.4")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.totalPages").value(2));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(doctorService).nearby(any(DoctorNearbyParams.class), pageable.capture());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(5, pageable.getValue().getPageSize());
    }

    @Test
    @DisplayName("3.4.6 nearby without coordinates is 422 BIZ-010")
    void nearbyWithoutCoordinatesIsRejected() throws Exception {
        when(doctorService.nearby(any(DoctorNearbyParams.class), any(Pageable.class)))
                .thenThrow(new ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException(
                        "مختصات جغرافیایی لازم است"));

        mockMvc.perform(get("/doctors/nearby"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BIZ-010"));
    }

    @Test
    @DisplayName("3.4.3 an unknown doctor is 404 RES-001")
    void unknownDoctorIsNotFound() throws Exception {
        when(doctorService.publicProfile(999L))
                .thenThrow(new ResourceNotFoundException("پزشک یافت نشد"));

        mockMvc.perform(get("/doctors/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("3.4.7 the own profile is DOCTOR-only: a patient gets 403 AUTH-011")
    void ownProfileRejectsOtherRoles() throws Exception {
        mockMvc.perform(get("/doctors/me/profile").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("3.4.7 a doctor reads the own profile")
    void ownProfileIsServedToDoctor() throws Exception {
        when(doctorService.ownProfile(USER_ID)).thenReturn(null);

        mockMvc.perform(get("/doctors/me/profile").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("3.4.8 a doctor cannot update the own profile: 403 AUTH-011")
    void doctorCannotUpdateOwnProfile() throws Exception {
        when(doctorService.updateOwnProfile(eq(USER_ID), any()))
                .thenThrow(new ForbiddenOperationException("profile is immutable"));

        mockMvc.perform(put("/doctors/me/profile").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"specialtyId\":3,\"isAcceptingBookings\":true}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("GET /doctors/me/pricing returns configured fees plus minFee and maxFee")
    void pricingReturnsLimitsToDoctor() throws Exception {
        when(doctorService.ownPricing(USER_ID)).thenReturn(pricing());

        mockMvc.perform(get("/doctors/me/pricing").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inPersonFee").value(500000))
                .andExpect(jsonPath("$.virtualFee").value(400000))
                .andExpect(jsonPath("$.currency").value("IRT"))
                .andExpect(jsonPath("$.minFee").value(10000))
                .andExpect(jsonPath("$.maxFee").value(10000000));
    }

    @Test
    @DisplayName("pricing endpoints are DOCTOR-only: a patient gets 403 AUTH-011")
    void pricingRejectsOtherRoles() throws Exception {
        mockMvc.perform(get("/doctors/me/pricing").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        mockMvc.perform(put("/doctors/me/pricing").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inPersonFee\":500000,\"virtualFee\":400000}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("PUT /doctors/me/pricing returns the saved fees and limits")
    void updatePricingReturnsSavedValues() throws Exception {
        when(doctorService.updatePricing(eq(USER_ID), any(DoctorPricingRequest.class)))
                .thenReturn(pricing());

        mockMvc.perform(put("/doctors/me/pricing").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inPersonFee\":500000,\"virtualFee\":400000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inPersonFee").value(500000))
                .andExpect(jsonPath("$.minFee").value(10000))
                .andExpect(jsonPath("$.maxFee").value(10000000));
    }

    @Test
    @DisplayName("an invalid pricing request maps to 422 VAL-010 with fieldErrors")
    void invalidPricingIs422() throws Exception {
        when(doctorService.updatePricing(eq(USER_ID), any(DoctorPricingRequest.class)))
                .thenThrow(new FieldValidationException("inPersonFee",
                        "مبلغ تعرفه باید بین 10000 و 10000000 تومان باشد"));

        mockMvc.perform(put("/doctors/me/pricing").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inPersonFee\":0,\"virtualFee\":null}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("inPersonFee"));
    }

    @Test
    @DisplayName("4.3.3 the approved review list is public")
    void reviewsArePublic() throws Exception {
        when(reviewService.listForDoctor(eq(12L), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/doctors/12/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    @DisplayName("3.4.14 the default doctor list page is newest reservation first: createdAt DESC, id DESC")
    void ownAppointmentsDefaultToNewestReservationFirst() throws Exception {
        when(appointmentService.listForDoctor(eq(USER_ID), isNull(), isNull(), isNull(),
                any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/doctors/me/appointments").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(appointmentService).listForDoctor(eq(USER_ID), isNull(), isNull(), isNull(),
                captor.capture());
        Pageable pageable = captor.getValue();
        assertEquals(0, pageable.getPageNumber());
        assertEquals(20, pageable.getPageSize());
        assertEquals(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")), pageable.getSort());
    }

    @Test
    @DisplayName("3.4.14 the doctor list keeps pagination and forwards the filters")
    void ownAppointmentsForwardFiltersAndPage() throws Exception {
        LocalDate day = LocalDate.parse("2026-11-09");
        when(appointmentService.listForDoctor(eq(USER_ID), eq(AppointmentStatus.CONFIRMED),
                eq(ConsultationType.VIRTUAL), eq(day), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 1, 5, 0, 0));

        mockMvc.perform(get("/doctors/me/appointments").with(as(RoleName.DOCTOR))
                        .param("status", "CONFIRMED")
                        .param("sessionType", "VIRTUAL")
                        .param("date", "2026-11-09")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(appointmentService).listForDoctor(eq(USER_ID), eq(AppointmentStatus.CONFIRMED),
                eq(ConsultationType.VIRTUAL), eq(day), captor.capture());
        assertEquals(1, captor.getValue().getPageNumber());
        assertEquals(5, captor.getValue().getPageSize());
        assertEquals(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")),
                captor.getValue().getSort());
    }

    @Test
    @DisplayName("3.4.14 a patient cannot read the doctor appointment list: 403 AUTH-011")
    void ownAppointmentsRejectPatient() throws Exception {
        mockMvc.perform(get("/doctors/me/appointments").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("3.4.14 a sort field outside the whitelist is 400 VAL-001")
    void ownAppointmentsRejectInvalidSort() throws Exception {
        mockMvc.perform(get("/doctors/me/appointments").with(as(RoleName.DOCTOR))
                        .param("sort", "nonsense"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VAL-001"));
    }
}
