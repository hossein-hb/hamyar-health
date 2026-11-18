package ir.ArkByte.hamyar.appointment.api.dto;

/** Patient identity shown to the doctor of an appointment (API 3.5). */
public record PatientSummaryResponse(
        Long id,
        String name) {
}
