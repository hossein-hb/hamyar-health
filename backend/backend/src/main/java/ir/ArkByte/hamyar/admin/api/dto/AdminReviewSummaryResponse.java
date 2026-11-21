package ir.ArkByte.hamyar.admin.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Review row of the admin moderation queue (API 3.7.7). */
public record AdminReviewSummaryResponse(
        Long id,
        Long appointmentId,
        Long doctorId,
        Long patientId,
        Integer rating,
        String comment,
        @JsonProperty("isApproved") boolean isApproved,
        Instant createdAt) {
}
