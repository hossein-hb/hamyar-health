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
import ir.ArkByte.hamyar.admin.api.dto.AdminUserSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AssessmentScenarioResponse;
import ir.ArkByte.hamyar.admin.service.AdminService;
import ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;
import ir.ArkByte.hamyar.user.domain.RoleName;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Admin verification, reference data and moderation (Sprint 3: 3.7.1-3.7.8; Sprint 4: 4.2.1). */
@Tag(name = "Administration", description = "Doctor verification, account status, specialty "
        + "reference data and review moderation. Every operation requires `ROLE_ADMIN`.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    /** 3.7.1 (S3) - the doctor verification queue. */
    @Operation(operationId = "listDoctorsForAdmin", summary = "List doctors by verification state",
            description = """
                    The verification queue: doctor profiles with their license, profile data and
                    current state. Filter by `status` to see the `PENDING` queue, the `VERIFIED`
                    doctors or the `REJECTED` ones.

                    Requires `ROLE_ADMIN`.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200", description = "One page of doctors."))
    @GetMapping("/doctors")
    public PageResponse<AdminDoctorSummaryResponse> doctors(
            @RequestParam(required = false) DoctorVerificationStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return adminService.doctors(status, pageable);
    }

    /** 3.7.2 (S3) - approve a pending or rejected doctor. */
    @Operation(operationId = "verifyDoctor", summary = "Approve a doctor",
            description = """
                    Sets `verificationStatus = VERIFIED` and `verifiedAt`, which makes the profile
                    searchable, allows the doctor to sign in and to publish slots, and notifies the
                    doctor (`DOCTOR_VERIFIED`). A `PENDING` or a `REJECTED` profile can be approved,
                    so a correction is possible.

                    Requires `ROLE_ADMIN`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The verified profile."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the doctor does not "
                    + "exist."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the doctor is already "
                    + "VERIFIED.")
    })
    @PatchMapping("/doctors/{id}/verify")
    public AdminDoctorSummaryResponse verify(@AuthenticationPrincipal HamyarPrincipal principal,
                                            @Parameter(description = "Doctor id.", example = "12")
                                            @PathVariable Long id) {
        return adminService.verify(principal.id(), id);
    }

    /** 3.7.3 (S3) - reject with a reason. */
    @Operation(operationId = "rejectDoctor", summary = "Reject a doctor",
            description = """
                    Sets `verificationStatus = REJECTED` with the required reason and notifies the
                    doctor (`DOCTOR_REJECTED`). A rejected doctor cannot sign in until approved
                    again. An already `VERIFIED` profile cannot be rejected from here.

                    Requires `ROLE_ADMIN`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The rejected profile."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the doctor does not "
                    + "exist."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the doctor is already "
                    + "VERIFIED and cannot be rejected.")
    })
    @PatchMapping("/doctors/{id}/reject")
    public AdminDoctorSummaryResponse reject(@AuthenticationPrincipal HamyarPrincipal principal,
                                            @Parameter(description = "Doctor id.", example = "12")
                                            @PathVariable Long id,
                                             @Valid @RequestBody AdminRejectDoctorRequest request) {
        return adminService.reject(principal.id(), id, request);
    }

    /** Administrator user search by role, active flag and text (name, e-mail, phone, national id). */
    @Operation(operationId = "listUsersForAdmin", summary = "Search accounts",
            description = """
                    ADMIN only. Paginated account list with optional filters for role and active
                    flag. `q` matches the full name, e-mail, phone or national id.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200", description = "One page of accounts."))
    @GetMapping("/users")
    public PageResponse<AdminUserSummaryResponse> users(
            @RequestParam(required = false) RoleName role,
            @Parameter(description = "Optional active flag.", example = "true")
            @RequestParam(required = false) Boolean isActive,
            @Parameter(description = "Search on name, e-mail, phone or national id.", example = "علی")
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return adminService.users(role, isActive, q, pageable);
    }

    /** 3.7.4 (S3) - enable or disable an account (never the caller's own). */
    @Operation(operationId = "updateUserStatus", summary = "Enable or disable an account",
            description = """
                    Sets the `isActive` flag of any account. A disabled account cannot sign in and
                    its live sessions stop working. An admin cannot change their own status, which
                    would lock them out.

                    Requires `ROLE_ADMIN`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated account summary."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the account does not "
                    + "exist."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the target is the caller's "
                    + "own account.")
    })
    @PatchMapping("/users/{id}/status")
    public UserSummaryResponse updateUserStatus(@AuthenticationPrincipal HamyarPrincipal principal,
                                               @Parameter(description = "User id.", example = "42")
                                               @PathVariable Long id,
                                                @Valid @RequestBody AdminUpdateUserStatusRequest request) {
        return adminService.updateUserStatus(principal.id(), id, request);
    }

    /** 3.7.5 (S3) - add a specialty; 409 BIZ-001 on a duplicate name. */
    @Operation(operationId = "createSpecialty", summary = "Add a specialty",
            description = """
                    Adds a medical specialty to the reference table, so it can be picked in doctor
                    registration and in the search filters. The name is unique.

                    Requires `ROLE_ADMIN`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The created specialty."),
            @ApiResponse(responseCode = "409", description = "`BIZ-001` another specialty already "
                    + "uses this name.")
    })
    @PostMapping("/specialties")
    @ResponseStatus(HttpStatus.CREATED)
    public SpecialtyResponse createSpecialty(@AuthenticationPrincipal HamyarPrincipal principal,
                                             @Valid @RequestBody AdminSpecialtyRequest request) {
        return adminService.createSpecialty(principal.id(), request);
    }

    /** 3.7.6 (S3) - rename a specialty. */
    @Operation(operationId = "updateSpecialty", summary = "Rename a specialty",
            description = "Renames a specialty of the reference table. The id is an integer, "
                    + "unlike the other resources. Requires `ROLE_ADMIN`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The renamed specialty."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the specialty does not "
                    + "exist."),
            @ApiResponse(responseCode = "409", description = "`BIZ-001` another specialty already "
                    + "uses this name.")
    })
    @PutMapping("/specialties/{id}")
    public SpecialtyResponse updateSpecialty(@AuthenticationPrincipal HamyarPrincipal principal,
                                            @Parameter(description = "Specialty id.", example = "4")
                                            @PathVariable Integer id,
                                             @Valid @RequestBody AdminSpecialtyRequest request) {
        return adminService.updateSpecialty(principal.id(), id, request);
    }

    /** 3.7.7 (S3) - the review moderation queue. */
    @Operation(operationId = "listReviewsForAdmin", summary = "List reviews for moderation",
            description = """
                    The moderation queue, newest first, with the appointment, doctor, author and
                    moderator details. Filter by `status` (`PENDING`, `APPROVED`, `REJECTED`);
                    omit it to see all reviews. The legacy `isApproved` flag is also accepted.

                    Requires `ROLE_ADMIN`.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200", description = "One page of reviews."))
    @GetMapping("/reviews")
    public PageResponse<AdminReviewSummaryResponse> reviews(
            @RequestParam(required = false) ReviewModerationStatus status,
            @RequestParam(required = false) Boolean isApproved,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return adminService.reviews(status, isApproved, pageable);
    }

    /** 3.7.9 (S3) - complete details of one review. */
    @Operation(operationId = "getReviewForAdmin", summary = "Read one review for moderation",
            description = """
                    All details of one review: text, rating, doctor, author, submission date,
                    moderation status, moderation timestamp and moderator. Available for PENDING,
                    APPROVED and REJECTED reviews.

                    Requires `ROLE_ADMIN`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The review details."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the review does not "
                    + "exist.")
    })
    @GetMapping("/reviews/{id}")
    public AdminReviewSummaryResponse review(
            @Parameter(description = "Review id.", example = "88") @PathVariable Long id) {
        return adminService.review(id);
    }

    /** 3.7.8 (S3) - approve a pending review. */
    @Operation(operationId = "approveReview", summary = "Approve a review",
            description = """
                    Makes a pending review public: it then appears in
                    `GET /doctors/{id}/reviews` and counts towards the doctor's rating. A review
                    that is already approved or rejected cannot be moderated again.

                    Requires `ROLE_ADMIN`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The approved review."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the review does not "
                    + "exist."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the review is already "
                    + "moderated.")
    })
    @PatchMapping("/reviews/{id}/approve")
    public AdminReviewSummaryResponse approveReview(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Review id.", example = "88") @PathVariable Long id) {
        return adminService.approveReview(principal.id(), id);
    }

    /** 3.7.10 (S3) - reject a pending review. */
    @Operation(operationId = "rejectReview", summary = "Reject a review",
            description = """
                    Marks a pending review as rejected. A rejected review stays invisible on the
                    doctor's public page and in the rating average. A review that is already
                    moderated cannot be changed.

                    Requires `ROLE_ADMIN`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The rejected review."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the review does not "
                    + "exist."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the review is already "
                    + "moderated.")
    })
    @PatchMapping("/reviews/{id}/reject")
    public AdminReviewSummaryResponse rejectReview(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Review id.", example = "88") @PathVariable Long id) {
        return adminService.rejectReview(principal.id(), id);
    }

    /** 4.2.1 (S4) - the static KPI-6 assessment scenario set. */
    @Operation(operationId = "listAssessmentScenarios", summary = "Read the assessment test scenarios",
            description = """
                    The static KPI-6 scenario set served from the classpath: an input text, the
                    expected specialty and whether an emergency is expected. It documents how the
                    assessment engine is measured and is not used by the patient flow.

                    Requires `ROLE_ADMIN`.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Every scenario."))
    @GetMapping("/assessment-scenarios")
    public List<AssessmentScenarioResponse> assessmentScenarios() {
        return adminService.assessmentScenarios();
    }
}
