package ir.ArkByte.hamyar.admin.api.dto;

/** One static assessment test scenario served from the classpath (API 4.2.1, KPI 6). */
public record AssessmentScenarioResponse(
        String scenarioId,
        String inputText,
        Integer expectedSpecialtyId,
        boolean expectedEmergency) {
}
