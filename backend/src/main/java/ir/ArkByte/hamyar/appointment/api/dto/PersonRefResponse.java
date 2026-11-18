package ir.ArkByte.hamyar.appointment.api.dto;

/** Reference to a user involved in an appointment, such as its canceller (API 3.5). */
public record PersonRefResponse(
        Long id,
        String name) {
}
