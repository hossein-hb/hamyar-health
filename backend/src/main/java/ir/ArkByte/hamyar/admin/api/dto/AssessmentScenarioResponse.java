package ir.ArkByte.hamyar.admin.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** One static assessment test scenario served from the classpath (API 4.2.1, KPI 6). */
@Schema(description = "One static assessment test scenario served from the classpath.")
public record AssessmentScenarioResponse(
        @Schema(description = "Stable identifier of the scenario.", example = "chest-pain-01",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String scenarioId,
        @Schema(description = "Symptom text fed to the assessment engine.",
                example = "درد قفسه سینه از دو ساعت پیش ادامه دارد.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String inputText,
        @Schema(description = "Specialty the engine is expected to suggest; null when the "
                + "scenario expects no specialty.", example = "3",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Integer expectedSpecialtyId,
        @Schema(description = "Whether the scenario is expected to be flagged as an emergency.",
                example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean expectedEmergency) {
}
