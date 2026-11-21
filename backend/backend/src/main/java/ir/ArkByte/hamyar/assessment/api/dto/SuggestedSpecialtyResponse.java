package ir.ArkByte.hamyar.assessment.api.dto;

/** Specialty suggested by an assessment; the API names the id {@code specialtyId} (API 4.1). */
public record SuggestedSpecialtyResponse(
        Integer specialtyId,
        String name) {
}
