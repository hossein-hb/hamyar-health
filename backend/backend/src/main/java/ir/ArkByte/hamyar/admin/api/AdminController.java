package ir.ArkByte.hamyar.admin.api;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.admin.api.dto.AdminDoctorSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AdminRejectDoctorRequest;
import ir.ArkByte.hamyar.admin.api.dto.AdminReviewSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AdminSpecialtyRequest;
import ir.ArkByte.hamyar.admin.api.dto.AdminUpdateUserStatusRequest;
import ir.ArkByte.hamyar.admin.api.dto.AssessmentScenarioResponse;
import ir.ArkByte.hamyar.admin.service.AdminService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;
import jakarta.validation.Valid;

/** Admin verification, reference data and moderation (Sprint 3: 3.7.1-3.7.8; Sprint 4: 4.2.1). */
@RestController
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    /** 3.7.1 (S3) - the doctor verification queue. */
    @GetMapping("/doctors")
    public PageResponse<AdminDoctorSummaryResponse> doctors(
            @RequestParam(required = false) DoctorVerificationStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return adminService.doctors(status, pageable);
    }

    /** 3.7.2 (S3) - approve a pending or rejected doctor. */
    @PatchMapping("/doctors/{id}/verify")
    public AdminDoctorSummaryResponse verify(@AuthenticationPrincipal HamyarPrincipal principal,
                                             @PathVariable Long id) {
        return adminService.verify(principal.id(), id);
    }

    /** 3.7.3 (S3) - reject with a reason. */
    @PatchMapping("/doctors/{id}/reject")
    public AdminDoctorSummaryResponse reject(@AuthenticationPrincipal HamyarPrincipal principal,
                                             @PathVariable Long id,
                                             @Valid @RequestBody AdminRejectDoctorRequest request) {
        return adminService.reject(principal.id(), id, request);
    }

    /** 3.7.4 (S3) - enable or disable an account (never the caller's own). */
    @PatchMapping("/users/{id}/status")
    public UserSummaryResponse updateUserStatus(@AuthenticationPrincipal HamyarPrincipal principal,
                                                @PathVariable Long id,
                                                @Valid @RequestBody AdminUpdateUserStatusRequest request) {
        return adminService.updateUserStatus(principal.id(), id, request);
    }

    /** 3.7.5 (S3) - add a specialty; 409 BIZ-001 on a duplicate name. */
    @PostMapping("/specialties")
    @ResponseStatus(HttpStatus.CREATED)
    public SpecialtyResponse createSpecialty(@AuthenticationPrincipal HamyarPrincipal principal,
                                             @Valid @RequestBody AdminSpecialtyRequest request) {
        return adminService.createSpecialty(principal.id(), request);
    }

    /** 3.7.6 (S3) - rename a specialty. */
    @PutMapping("/specialties/{id}")
    public SpecialtyResponse updateSpecialty(@AuthenticationPrincipal HamyarPrincipal principal,
                                             @PathVariable Integer id,
                                             @Valid @RequestBody AdminSpecialtyRequest request) {
        return adminService.updateSpecialty(principal.id(), id, request);
    }

    /** 3.7.7 (S3) - the review moderation queue. */
    @GetMapping("/reviews")
    public PageResponse<AdminReviewSummaryResponse> reviews(
            @RequestParam(required = false) Boolean isApproved,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return adminService.reviews(isApproved, pageable);
    }

    /** 3.7.8 (S3) - approve a review; there is no reject state. */
    @PatchMapping("/reviews/{id}/approve")
    public AdminReviewSummaryResponse approveReview(@AuthenticationPrincipal HamyarPrincipal principal,
                                                    @PathVariable Long id) {
        return adminService.approveReview(principal.id(), id);
    }

    /** 4.2.1 (S4) - the static KPI-6 assessment scenario set. */
    @GetMapping("/assessment-scenarios")
    public List<AssessmentScenarioResponse> assessmentScenarios() {
        return adminService.assessmentScenarios();
    }
}
