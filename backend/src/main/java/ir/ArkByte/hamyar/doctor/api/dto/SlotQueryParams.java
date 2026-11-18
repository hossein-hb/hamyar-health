package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.LocalDate;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;

/** Query parameters of GET /doctors/{id}/slots and GET /doctors/me/slots (API 3.4.4, 3.4.11). */
public record SlotQueryParams(
        LocalDate from,
        LocalDate to,
        ConsultationType sessionType) {
}
