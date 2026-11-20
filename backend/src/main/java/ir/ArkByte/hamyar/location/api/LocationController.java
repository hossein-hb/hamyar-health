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

/** Public geography reference for the doctor filters (phase 3.5; additive endpoints). */
@RestController
@RequestMapping("/locations")
public class LocationController {

    private final LocationService locationService;

    public LocationController(LocationService locationService) {
        this.locationService = locationService;
    }

    /** GET /locations/provinces - all 31 provinces. */
    @GetMapping("/provinces")
    public List<ProvinceResponse> provinces() {
        return locationService.provinces();
    }

    /** GET /locations/provinces/{id}/cities. */
    @GetMapping("/provinces/{id}/cities")
    public List<CityResponse> cities(@PathVariable Long id) {
        return locationService.cities(id);
    }

    /** GET /locations/cities/{id}/districts - distinct districts of verified doctors. */
    @GetMapping("/cities/{id}/districts")
    public List<DistrictResponse> districts(@PathVariable Long id) {
        return locationService.districts(id);
    }
}
