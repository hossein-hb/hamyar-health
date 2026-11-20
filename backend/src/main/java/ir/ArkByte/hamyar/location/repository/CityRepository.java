package ir.ArkByte.hamyar.location.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.location.domain.City;

/** Persistence access for the {@code cities} reference table. */
@Repository
public interface CityRepository extends JpaRepository<City, Long> {

    /** GET /locations/provinces/{id}/cities. */
    List<City> findByProvinceIdOrderByNameAsc(Long provinceId);

    /** District list: validate that the city exists before looking for its districts. */
    boolean existsByIdAndProvinceId(Long id, Long provinceId);
}
