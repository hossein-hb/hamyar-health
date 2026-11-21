package ir.ArkByte.hamyar.location.api.dto;

/** One entry of GET /locations/provinces/{id}/cities. */
public record CityResponse(Long id, String name, Long provinceId) {
}
