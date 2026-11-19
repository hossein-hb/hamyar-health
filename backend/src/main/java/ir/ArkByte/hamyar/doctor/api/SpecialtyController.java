package ir.ArkByte.hamyar.doctor.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.doctor.service.SpecialtyService;

/** Reference data (Sprint 3: 3.4.1). */
@RestController
@RequestMapping("/specialties")
public class SpecialtyController {

    private final SpecialtyService specialtyService;

    public SpecialtyController(SpecialtyService specialtyService) {
        this.specialtyService = specialtyService;
    }

    /** 3.4.1 (S3) - the specialty picker; public. */
    @GetMapping
    public List<SpecialtyResponse> list() {
        return specialtyService.list();
    }
}
