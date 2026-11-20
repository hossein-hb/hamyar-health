package ir.ArkByte.hamyar.location.api.dto;

/** One entry of GET /locations/provinces. */
public record ProvinceResponse(Long id, String name, String code) {
}
