package ir.ArkByte.hamyar.appointment.api;

import java.net.URI;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.appointment.api.dto.ConfirmBookingProposalRequest;
import ir.ArkByte.hamyar.appointment.api.dto.UpdateBookingProposalRequest;
import ir.ArkByte.hamyar.appointment.api.dto.VoiceBookingRequest;
import ir.ArkByte.hamyar.appointment.api.dto.VoiceBookingResponse;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import jakarta.validation.Valid;

/**
 * Voice and text booking proposals (Sprint 3: 3.6.1-3.6.5).
 *
 * <p>The audio variant currently answers {@code 503 SRV-002} because the speech-to-text client is
 * a documented stub; the text variant works end to end.</p>
 */
@RestController
@RequestMapping("/voice-assistant/appointments")
public class BookingProposalController {

    private final BookingProposalService proposalService;

    public BookingProposalController(BookingProposalService proposalService) {
        this.proposalService = proposalService;
    }

    /** 3.6.1 (S3) - text variant. */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VoiceBookingResponse createFromText(@AuthenticationPrincipal HamyarPrincipal principal,
                                               @Valid @RequestBody VoiceBookingRequest request) {
        return proposalService.createFromText(principal.id(), request);
    }

    /** 3.6.1 (S3) - audio variant (multipart {@code audio}). */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VoiceBookingResponse createFromAudio(@AuthenticationPrincipal HamyarPrincipal principal,
                                                @RequestPart("audio") MultipartFile audio) {
        return proposalService.createFromAudio(principal.id(), audio);
    }

    /** 3.6.2 (S3) - view a proposal; stale drafts become EXPIRED. */
    @GetMapping("/{proposalId}")
    public BookingProposalResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                       @PathVariable Long proposalId) {
        return proposalService.get(principal.id(), proposalId);
    }

    /** 3.6.3 (S3) - refine doctor, slot and session type. */
    @PutMapping("/{proposalId}")
    public BookingProposalResponse update(@AuthenticationPrincipal HamyarPrincipal principal,
                                          @PathVariable Long proposalId,
                                          @Valid @RequestBody UpdateBookingProposalRequest request) {
        return proposalService.update(principal.id(), proposalId, request);
    }

    /** 3.6.4 (S3) - confirm the proposal and book the slot. */
    @PostMapping("/{proposalId}/confirm")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<BookAppointmentResponse> confirm(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PathVariable Long proposalId,
            @RequestBody(required = false) ConfirmBookingProposalRequest request) {
        BookAppointmentResponse booked = proposalService.confirm(principal.id(), proposalId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/appointments/{id}").buildAndExpand(booked.id()).toUri();
        return ResponseEntity.created(location).body(booked);
    }

    /** 3.6.5 (S3) - discard the proposal. */
    @DeleteMapping("/{proposalId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reject(@AuthenticationPrincipal HamyarPrincipal principal,
                       @PathVariable Long proposalId) {
        proposalService.reject(principal.id(), proposalId);
    }
}
