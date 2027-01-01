package ir.ArkByte.hamyar.location.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.location.domain.Address;

/** Persistence access for the doctor-owned addresses (stage 1: Doctor 1-N Address). */
@Repository
public interface AddressRepository extends JpaRepository<Address, Long> {

    /** Own addresses of one doctor, the primary row first. */
    List<Address> findByDoctorIdOrderByPrimaryDescIdAsc(Long doctorId);

    /** Own address lookup: an id of another doctor is reported as not found. */
    Optional<Address> findByIdAndDoctorId(Long id, Long doctorId);

    /** The single primary address of a doctor, when one is marked. */
    Optional<Address> findByDoctorIdAndPrimaryTrue(Long doctorId);

    long countByDoctorId(Long doctorId);
}
