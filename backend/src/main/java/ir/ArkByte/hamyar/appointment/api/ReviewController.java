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
import jakarta.validation.Valid;

/** Moderated reviews (Sprint 4: 4.3.2-4.3.4). */
@RestController
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    /** 4.3.2 (S4) - review a completed visit; created unapproved. */
    @PostMapping("/appointments/{id}/review")
    @PreAuthorize("hasAnyRole('PATIENT','ELDERLY')")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                 @PathVariable Long id,
                                 @Valid @RequestBody CreateReviewRequest request) {
        return reviewService.create(principal.id(), id, request);
    }

    /** 4.3.3 (S4) - approved reviews of a VERIFIED doctor, newest first; public. */
    @GetMapping("/doctors/{id}/reviews")
    public PageResponse<ReviewResponse> listForDoctor(
            @PathVariable("id") Long doctorId,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return reviewService.listForDoctor(doctorId, pageable);
    }

    /** 4.3.4 (S4) - delete an own review. */
    @DeleteMapping("/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HamyarPrincipal principal, @PathVariable Long id) {
        reviewService.delete(principal.id(), id);
    }
}
