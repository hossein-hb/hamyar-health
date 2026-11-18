package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

/**
 * Attendance data of a booking preview (API 3.5.1): video visits carry the moment the join link
 * becomes available, in-person visits carry the clinic address.
 */
public record AttendanceResponse(
        AttendanceMethod method,
        String locationAddress,
        Instant joinUrlAvailableFrom) {
}
