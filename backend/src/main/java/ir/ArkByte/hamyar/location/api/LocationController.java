package ir.ArkByte.hamyar.location.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.location.api.dto.CityResponse;
import ir.ArkByte.hamyar.location.api.dto.DistrictResponse;
import ir.ArkByte.hamyar.location.api.dto.ProvinceResponse;
import ir.ArkByte.hamyar.location.service.LocationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Public geography reference for the doctor filters (phase 3.5; additive endpoints). */
@Tag(name = "Locations", description = "Public geography reference data used by the doctor "
        + "filters and the structured clinic address.")
@RestController
@RequestMapping("/locations")
public class LocationController {

    private final LocationService locationService;

    public LocationController(LocationService locationService) {
        this.locationService = locationService;
    }

    /** GET /locations/provinces - all 31 provinces. */
    @Operation(operationId = "listProvinces", summary = "List the provinces",
            description = "All provinces as `{id, name, code}`. Public: no access token required.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Every province."))
    @GetMapping("/provinces")
    public List<ProvinceResponse> provinces() {
        return locationService.provinces();
    }

    /** GET /locations/provinces/{id}/cities. */
    @Operation(operationId = "listCities", summary = "List the cities of a province",
            description = "The cities of one province. Public: no access token required.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The province's cities."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the province does not "
                    + "exist.")
    })
    @GetMapping("/provinces/{id}/cities")
    public List<CityResponse> cities(
            @Parameter(description = "Province id.", example = "1") @PathVariable Long id) {
        return locationService.cities(id);
    }

    /** GET /locations/cities/{id}/districts - distinct districts of verified doctors. */
    @Operation(operationId = "listDistricts", summary = "List the districts of a city",
            description = """
                    The districts that at least one VERIFIED doctor has an address in, so the
                    filter never offers a district with no result.

                    Public: no access token required.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The available district names."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the city does not "
                    + "exist.")
    })
    @GetMapping("/cities/{id}/districts")
    public List<DistrictResponse> districts(
            @Parameter(description = "City id.", example = "12") @PathVariable Long id) {
        return locationService.districts(id);
    }
}
