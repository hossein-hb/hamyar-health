package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;

/**
 * Attendance details of one appointment returned only to its two parties (API 3.5.9).
 * {@code joinUrl} is null for in-person visits and null outside the availability window.
 */
public record SessionInfoResponse(
        ConsultationType sessionType,
        String locationAddress,
        String joinUrl,
        Instant startAt,
        Instant endAt,
        AppointmentStatus status) {
}
