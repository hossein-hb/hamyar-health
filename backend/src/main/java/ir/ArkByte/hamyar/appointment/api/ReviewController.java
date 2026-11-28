package ir.ArkByte.hamyar.appointment.api;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.appointment.api.dto.CreateReviewRequest;
import ir.ArkByte.hamyar.appointment.api.dto.ReviewResponse;
import ir.ArkByte.hamyar.appointment.service.ReviewService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Moderated reviews (Sprint 4: 4.3.2-4.3.4). */
@Tag(name = "Reviews", description = "Patient reviews of completed visits. A review is created "
        + "unapproved and only becomes public after an admin approved it.")
@RestController
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    /** 4.3.2 (S4) - review a completed visit; created unapproved. */
    @Operation(operationId = "createReview", summary = "Review a completed visit",
            description = """
                    Stores a 1-5 rating and an optional comment for an appointment of the caller
                    that is `COMPLETED`. The review starts unapproved and only appears in the
                    doctor's public review list after `PATCH /admin/reviews/{id}/approve`.

                    Requires `ROLE_PATIENT` and ownership of the appointment.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The created, unapproved review."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist or does not belong to the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-001` this appointment already "
                    + "has a review."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the appointment is not "
                    + "completed.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/appointments/{id}/review")
    @PreAuthorize("hasRole('PATIENT')")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                 @Parameter(description = "Appointment id.", example = "501")
                                 @PathVariable Long id,
                                 @Valid @RequestBody CreateReviewRequest request) {
        return reviewService.create(principal.id(), id, request);
    }

    /** 4.3.3 (S4) - approved reviews of a VERIFIED doctor, newest first; public. */
    @Operation(operationId = "listDoctorReviews", summary = "List a doctor's approved reviews",
            description = """
                    The public, approved reviews of a VERIFIED doctor, newest first. Unapproved
                    reviews are invisible here, and the projection carries no patient identity.

                    Public: no access token required.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "One page of approved reviews."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no VERIFIED doctor has "
                    + "this id.")
    })
    @GetMapping("/doctors/{id}/reviews")
    public PageResponse<ReviewResponse> listForDoctor(
            @Parameter(description = "Doctor id.", example = "12") @PathVariable("id") Long doctorId,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return reviewService.listForDoctor(doctorId, pageable);
    }

    /** 4.3.4 (S4) - delete an own review. */
    @Operation(operationId = "deleteReview", summary = "Delete an own review",
            description = """
                    Removes a review the caller wrote, approved or not. Deleting it also removes it
                    from the doctor's public list and from the rating average.

                    Any authenticated role; only the author can delete the review.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The review is gone."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such review was written "
                    + "by the caller.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HamyarPrincipal principal,
                       @Parameter(description = "Review id.", example = "88") @PathVariable Long id) {
        reviewService.delete(principal.id(), id);
    }
}
