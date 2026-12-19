package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

import ir.ArkByte.hamyar.admin.api.AdminController;
import ir.ArkByte.hamyar.admin.api.dto.AdminDoctorSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AdminReviewSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AssessmentScenarioResponse;
import ir.ArkByte.hamyar.admin.service.AdminService;
import ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract of the admin panel (3.7.1-3.7.8, 4.2.1). */
@WebMvcTest(AdminController.class)
class AdminControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminService adminService;

    private AdminReviewSummaryResponse review(ReviewModerationStatus status, String moderatorName) {
        return new AdminReviewSummaryResponse(77L, 501L, 12L, "دکتر مریم احمدی", 41L,
                "سارا محمدی", 5, "برخورد بسیار خوب بود", status, NOW, NOW,
                moderatorName == null ? null : 1L, moderatorName);
    }

    private AdminDoctorSummaryResponse pendingDoctor() {
        return new AdminDoctorSummaryResponse(20L, "دکتر مریم احمدی", "maryam@example.com",
                "LIC-12345", DoctorVerificationStatus.PENDING,
                new SpecialtyResponse(3, "Cardiology"), "bio", "Tehran", null, null, null);
    }

    @Test
    @DisplayName("3.7.2 an admin approves a doctor and gets 200")
    void verifyIsServedToAdmin() throws Exception {
        when(adminService.verify(eq(USER_ID), eq(20L))).thenReturn(pendingDoctor());

        mockMvc.perform(patch("/admin/doctors/20/verify").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.licenseNumber").value("LIC-12345"));
    }

    @Test
    @DisplayName("3.7.2 a patient gets 403 AUTH-011")
    void verifyRejectsNonAdmin() throws Exception {
        mockMvc.perform(patch("/admin/doctors/20/verify").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("3.7.2 an unknown doctor is 404 RES-001")
    void verifyUnknownDoctorIsNotFound() throws Exception {
        when(adminService.verify(eq(USER_ID), eq(99L)))
                .thenThrow(new ResourceNotFoundException("پزشک یافت نشد"));

        mockMvc.perform(patch("/admin/doctors/99/verify").with(as(RoleName.ADMIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("4.2.1 the static scenario set is served to an admin")
    void scenariosAreServed() throws Exception {
        when(adminService.assessmentScenarios()).thenReturn(List.of(
                new AssessmentScenarioResponse("AI-001", "درد قفسه سینه", 3, true)));

        mockMvc.perform(get("/admin/assessment-scenarios").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].scenarioId").value("AI-001"))
                .andExpect(jsonPath("$[0].expectedEmergency").value(true));
    }

    @Test
    @DisplayName("3.7.7 the admin review list filters by moderation status and returns full details")
    void reviewsAreListedWithStatusFilter() throws Exception {
        when(adminService.reviews(eq(ReviewModerationStatus.PENDING), isNull(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(review(ReviewModerationStatus.PENDING, null)),
                        0, 20, 1, 1));

        mockMvc.perform(get("/admin/reviews").param("status", "PENDING")
                        .with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].moderationStatus").value("PENDING"))
                .andExpect(jsonPath("$.content[0].doctorName").value("دکتر مریم احمدی"))
                .andExpect(jsonPath("$.content[0].patientName").value("سارا محمدی"))
                .andExpect(jsonPath("$.content[0].comment").value("برخورد بسیار خوب بود"));
    }

    @Test
    @DisplayName("3.7.9 the admin can open one review with moderation details")
    void reviewDetailIsServed() throws Exception {
        when(adminService.review(77L))
                .thenReturn(review(ReviewModerationStatus.APPROVED, "مدیر سامانه"));

        mockMvc.perform(get("/admin/reviews/77").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(77))
                .andExpect(jsonPath("$.moderationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.moderatorName").value("مدیر سامانه"));
    }

    @Test
    @DisplayName("3.7.8 approving a review returns APPROVED")
    void reviewApproveIsServed() throws Exception {
        when(adminService.approveReview(USER_ID, 77L))
                .thenReturn(review(ReviewModerationStatus.APPROVED, "مدیر سامانه"));

        mockMvc.perform(patch("/admin/reviews/77/approve").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderationStatus").value("APPROVED"));
    }

    @Test
    @DisplayName("3.7.10 rejecting a review returns REJECTED")
    void reviewRejectIsServed() throws Exception {
        when(adminService.rejectReview(USER_ID, 77L))
                .thenReturn(review(ReviewModerationStatus.REJECTED, "مدیر سامانه"));

        mockMvc.perform(patch("/admin/reviews/77/reject").with(as(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderationStatus").value("REJECTED"));
    }

    @Test
    @DisplayName("3.7.7 a patient cannot list reviews for moderation")
    void patientCannotListReviewQueue() throws Exception {
        mockMvc.perform(get("/admin/reviews").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("3.7.1 an anonymous admin call is 401")
    void adminRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/admin/doctors"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }
}
