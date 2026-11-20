package ir.ArkByte.hamyar.location.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.location.domain.Province;

/** Persistence access for the {@code provinces} reference table. */
@Repository
public interface ProvinceRepository extends JpaRepository<Province, Long> {

    /** GET /locations/provinces: alphabetical, as the picker shows them. */
    List<Province> findAllByOrderByNameAsc();
}
