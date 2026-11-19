package ir.ArkByte.hamyar.appointment.api;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.appointment.api.dto.SessionInfoResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest;
import ir.ArkByte.hamyar.appointment.service.SessionService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import jakarta.validation.Valid;

/** Attendance details and the video link (Sprint 3: 3.5.9-3.5.10; NFR-04). */
@RestController
@RequestMapping("/appointments")
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    /** 3.5.9 (S3) - the join link only inside the window, to the two parties. */
    @GetMapping("/{id}/session")
    public SessionInfoResponse session(@AuthenticationPrincipal HamyarPrincipal principal,
                                       @PathVariable Long id) {
        return sessionService.session(principal.id(), id);
    }

    /** 3.5.10 (S3) - the doctor replaces the slot's video link. */
    @PutMapping("/{id}/session/link")
    @PreAuthorize("hasRole('DOCTOR')")
    public SessionInfoResponse updateLink(@AuthenticationPrincipal HamyarPrincipal principal,
                                          @PathVariable Long id,
                                          @Valid @RequestBody SessionLinkRequest request) {
        return sessionService.updateLink(principal.id(), id, request);
    }
}
