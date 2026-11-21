package ir.ArkByte.hamyar.doctor.service;

import java.util.List;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;

/**
 * Bridges the two session-type enums: a booking carries a concrete {@link ConsultationType}
 * ({@code IN_PERSON}/{@code VIRTUAL}) while a slot may additionally be {@code BOTH} (ERD D26).
 */
public final class SlotTypes {

    private SlotTypes() {
    }

    /** The slot type a requested consultation matches, or null when no filter was requested. */
    public static SlotSessionType of(ConsultationType type) {
        return type == null ? null : SlotSessionType.valueOf(type.name());
    }

    /** Every slot type that can serve the requested consultation; all three when unfiltered. */
    public static List<SlotSessionType> serving(ConsultationType type) {
        if (type == null) {
            return List.of(SlotSessionType.IN_PERSON, SlotSessionType.VIRTUAL, SlotSessionType.BOTH);
        }
        return List.of(SlotSessionType.valueOf(type.name()), SlotSessionType.BOTH);
    }

    /** Whether a slot of the given type can host the concrete consultation. */
    public static boolean accepts(SlotSessionType slotType, ConsultationType requested) {
        return slotType == SlotSessionType.BOTH || slotType.name().equals(requested.name());
    }

    /** The concrete consultation a typed slot implies; null for {@code BOTH} (patient chooses). */
    public static ConsultationType concreteOf(SlotSessionType slotType) {
        return slotType == SlotSessionType.BOTH ? null : ConsultationType.valueOf(slotType.name());
    }
}
