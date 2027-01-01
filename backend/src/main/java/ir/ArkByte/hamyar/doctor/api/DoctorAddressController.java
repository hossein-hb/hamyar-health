package ir.ArkByte.hamyar.doctor.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.doctor.api.dto.AddressRequest;
import ir.ArkByte.hamyar.doctor.api.dto.AddressResponse;
import ir.ArkByte.hamyar.location.service.AddressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Saved structured addresses of the signed-in doctor (stage 1: Doctor 1-N Address).
 *
 * <p>Every endpoint requires {@code ROLE_DOCTOR}; an address id that belongs to another doctor is
 * reported as 404 RES-001, the same as a missing one.</p>
 */
@Tag(name = "Doctor Addresses", description = "The signed-in doctor's saved structured addresses.")
@RestController
@RequestMapping("/doctors/me/addresses")
public class DoctorAddressController {

    private final AddressService addressService;

    public DoctorAddressController(AddressService addressService) {
        this.addressService = addressService;
    }

    @Operation(operationId = "listOwnAddresses", summary = "List the own saved addresses",
            description = "All saved addresses of the signed-in doctor, the primary row first. "
                    + "Requires `ROLE_DOCTOR`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The doctor's addresses."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the caller is not a doctor.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    @PreAuthorize("hasRole('DOCTOR')")
    public List<AddressResponse> list(@AuthenticationPrincipal HamyarPrincipal principal) {
        return addressService.list(principal.id());
    }

    @Operation(operationId = "createOwnAddress", summary = "Save a new address",
            description = "Creates one address for the signed-in doctor. `cityId` is required. "
                    + "Setting `isPrimary=true` unsets the previous primary address of the same "
                    + "doctor; the doctor's first address is primary automatically. "
                    + "Requires `ROLE_DOCTOR`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The created address."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the caller is not a doctor."),
            @ApiResponse(responseCode = "422", description = "`VAL-010` or `BIZ-010` the body is invalid or the city does not exist.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public AddressResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                  @Valid @RequestBody AddressRequest request) {
        return addressService.create(principal.id(), request);
    }

    @Operation(operationId = "updateOwnAddress", summary = "Edit a saved address",
            description = "Partial edit of one own address: every component `null` means "
                    + "\"leave unchanged\"; `cityId` is required in the body. Setting "
                    + "`isPrimary=true` unsets the previous primary address of the same doctor. "
                    + "Requires `ROLE_DOCTOR`; an id of another doctor is 404 RES-001.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated address."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the caller is not a doctor."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such address belongs to the caller."),
            @ApiResponse(responseCode = "422", description = "`VAL-010` or `BIZ-010` the body is invalid or the city does not exist.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/{addressId}")
    @PreAuthorize("hasRole('DOCTOR')")
    public AddressResponse update(@AuthenticationPrincipal HamyarPrincipal principal,
                                  @Parameter(description = "Address id.", example = "7")
                                  @PathVariable Long addressId,
                                  @Valid @RequestBody AddressRequest request) {
        return addressService.update(principal.id(), addressId, request);
    }

    @Operation(operationId = "deleteOwnAddress", summary = "Remove a saved address",
            description = "Deletes one own address. An address that a slot references is "
                    + "rejected with 409 BIZ-004. Requires `ROLE_DOCTOR`; an id of another doctor "
                    + "is 404 RES-001.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The address is gone."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the caller is not a doctor."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such address belongs to the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` a slot references this address.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/{addressId}")
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HamyarPrincipal principal,
                       @Parameter(description = "Address id.", example = "7")
                       @PathVariable Long addressId) {
        addressService.delete(principal.id(), addressId);
    }
}
