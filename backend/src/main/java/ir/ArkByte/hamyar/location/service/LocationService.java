package ir.ArkByte.hamyar.location.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.location.api.dto.CityResponse;
import ir.ArkByte.hamyar.location.api.dto.DistrictResponse;
import ir.ArkByte.hamyar.location.api.dto.ProvinceResponse;
import ir.ArkByte.hamyar.location.repository.CityRepository;
import ir.ArkByte.hamyar.location.repository.ProvinceRepository;

/**
 * Read-only geography lookups that back the doctor filters (phase 3.5).
 *
 * <p>The district list is derived from the addresses of <em>verified</em> doctors, so the picker
 * only offers districts where a patient can actually find someone.</p>
 */
@Service
@Transactional(readOnly = true)
public class LocationService {

    private final ProvinceRepository provinceRepository;
    private final CityRepository cityRepository;
    private final DoctorRepository doctorRepository;

    public LocationService(ProvinceRepository provinceRepository, CityRepository cityRepository,
                           DoctorRepository doctorRepository) {
        this.provinceRepository = provinceRepository;
        this.cityRepository = cityRepository;
        this.doctorRepository = doctorRepository;
    }

    /** GET /locations/provinces. */
    public List<ProvinceResponse> provinces() {
        return provinceRepository.findAllByOrderByNameAsc().stream()
                .map(province -> new ProvinceResponse(province.getId(), province.getName(),
                        province.getCode()))
                .toList();
    }

    /** GET /locations/provinces/{id}/cities; 404 when the province does not exist. */
    public List<CityResponse> cities(Long provinceId) {
        if (!provinceRepository.existsById(provinceId)) {
            throw new ResourceNotFoundException("استان یافت نشد");
        }
        return cityRepository.findByProvinceIdOrderByNameAsc(provinceId).stream()
                .map(city -> new CityResponse(city.getId(), city.getName(),
                        city.getProvince().getId()))
                .toList();
    }

    /** GET /locations/cities/{id}/districts, distinct over verified doctors' addresses. */
    public List<DistrictResponse> districts(Long cityId) {
        if (!cityRepository.existsById(cityId)) {
            throw new ResourceNotFoundException("شهر یافت نشد");
        }
        return doctorRepository.findDistrictsOfVerifiedDoctors(cityId,
                        DoctorVerificationStatus.VERIFIED).stream()
                .map(DistrictResponse::new)
                .toList();
    }
}
