package ir.ArkByte.hamyar.doctor.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Booking state of one availability slot (API 3.4.4).
 *
 * <p>{@link #AVAILABLE} is the only value a patient may book; the other three explain why a window
 * cannot be picked, without revealing anything about the appointment that holds it.</p>
 */
@Schema(description = "Booking state of one availability slot.")
public enum SlotStatus {

    /** Free, open and in the future: bookable right now. */
    AVAILABLE,

    /** An active (PENDING, CONFIRMED or PENDING_PAYMENT) appointment holds the window. */
    BOOKED,

    /** The doctor closed the window, so it is outside the offered hours. */
    UNAVAILABLE,

    /** The window starts in the past. */
    PAST
}
