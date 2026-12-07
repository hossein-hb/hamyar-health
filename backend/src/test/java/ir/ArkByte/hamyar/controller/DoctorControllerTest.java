package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.appointment.api.ReviewController;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.appointment.service.ReviewService;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.DoctorController;
import ir.ArkByte.hamyar.doctor.api.SpecialtyController;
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
                null, null);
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
                .andExpect(jsonPath("$.content[0].name").value("دکتر مریم احمدی"));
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
    @DisplayName("4.3.3 the approved review list is public")
    void reviewsArePublic() throws Exception {
        when(reviewService.listForDoctor(eq(12L), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/doctors/12/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }
}
