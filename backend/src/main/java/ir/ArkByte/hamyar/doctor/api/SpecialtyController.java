package ir.ArkByte.hamyar.doctor.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.doctor.service.SpecialtyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Reference data (Sprint 3: 3.4.1). */
@Tag(name = "Specialties", description = "Medical specialty reference data.")
@RestController
@RequestMapping("/specialties")
public class SpecialtyController {

    private final SpecialtyService specialtyService;

    public SpecialtyController(SpecialtyService specialtyService) {
        this.specialtyService = specialtyService;
    }

    /** 3.4.1 (S3) - the specialty picker; public. */
    @Operation(operationId = "listSpecialties", summary = "List the medical specialties",
            description = """
                    The specialty picker, ordered by name. Used by the doctor registration and the
                    admin console.

                    Public: no access token required.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200",
            description = "Every specialty as `{id, name}`; an empty array when the reference "
                    + "table is empty."))
    @GetMapping
    public List<SpecialtyResponse> list() {
        return specialtyService.list();
    }
}
