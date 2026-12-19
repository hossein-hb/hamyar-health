package ir.ArkByte.hamyar.controller;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.admin.api.AdminController;
import ir.ArkByte.hamyar.admin.service.AdminService;
import ir.ArkByte.hamyar.user.domain.RoleName;

/**
 * Role rules of the admin surface, exercised through the real filter chain and method security.
 *
 * <p>Doctor approval is the gate between a pending profile and public visibility, so a patient or a
 * doctor must never be able to call it — not even when the request is otherwise perfectly
 * authenticated and carries a valid CSRF token.</p>
 */
@WebMvcTest(AdminController.class)
class AdminAuthorizationTest extends WebMvcTestSupport {

    private static final String VERIFY = "/admin/doctors/5/verify";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminService adminService;

    @Test
    @DisplayName("ROLE_ADMIN may approve a doctor")
    void adminMayApproveADoctor() throws Exception {
        when(adminService.verify(USER_ID, 5L)).thenReturn(null);

        mockMvc.perform(patch(VERIFY).with(as(RoleName.ADMIN)))
                .andExpect(status().isOk());

        verify(adminService).verify(USER_ID, 5L);
    }

    @Test
    @DisplayName("ROLE_PATIENT cannot approve a doctor")
    void patientCannotApproveADoctor() throws Exception {
        mockMvc.perform(patch(VERIFY).with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        verify(adminService, never()).verify(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("ROLE_DOCTOR cannot approve itself or another doctor")
    void doctorCannotApproveADoctor() throws Exception {
        mockMvc.perform(patch(VERIFY).with(as(RoleName.DOCTOR)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        verify(adminService, never()).verify(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("ROLE_PATIENT and ROLE_DOCTOR cannot read or moderate reviews")
    void nonAdminCannotModerateReviews() throws Exception {
        for (RoleName role : new RoleName[] {RoleName.PATIENT, RoleName.DOCTOR}) {
            mockMvc.perform(get("/admin/reviews").with(as(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AUTH-011"));
            mockMvc.perform(get("/admin/reviews/9").with(as(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AUTH-011"));
            mockMvc.perform(patch("/admin/reviews/9/approve").with(as(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AUTH-011"));
            mockMvc.perform(patch("/admin/reviews/9/reject").with(as(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AUTH-011"));
        }

        verify(adminService, never()).reviews(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        verify(adminService, never()).approveReview(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
        verify(adminService, never()).rejectReview(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("an anonymous caller gets 401, not 403")
    void anonymousCallerIsUnauthorized() throws Exception {
        mockMvc.perform(patch(VERIFY).with(csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }
}
