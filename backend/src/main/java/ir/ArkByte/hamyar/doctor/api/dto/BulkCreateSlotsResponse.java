package ir.ArkByte.hamyar.doctor.api.dto;

/** Result of the recurring weekly slot generator (API 3.4.10). */
public record BulkCreateSlotsResponse(
        int createdCount,
        int skippedConflicts) {
}
