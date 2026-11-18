package ir.ArkByte.hamyar.doctor.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;

/** Medical specialties reference data (Sprint 3: 3.4.1). */
@Service
@Transactional(readOnly = true)
public class SpecialtyService {

    private final SpecialtyRepository specialtyRepository;
    private final DoctorMapper doctorMapper;

    public SpecialtyService(SpecialtyRepository specialtyRepository, DoctorMapper doctorMapper) {
        this.specialtyRepository = specialtyRepository;
        this.doctorMapper = doctorMapper;
    }

    /** Sprint 3: GET /specialties - the picker used by registration, search and the assessment. */
    public List<SpecialtyResponse> list() {
        return specialtyRepository.findAllByOrderByNameAsc().stream()
                .map(doctorMapper::toSpecialty)
                .toList();
    }
}
