package ir.ArkByte.hamyar.payment.api;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.DoctorWithdrawalRequest;
import ir.ArkByte.hamyar.payment.api.dto.DoctorWithdrawalResponse;
import ir.ArkByte.hamyar.payment.service.DoctorWithdrawalService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/doctors/me/withdrawals")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('DOCTOR')")
public class DoctorWithdrawalController {

    private final DoctorWithdrawalService withdrawals;

    public DoctorWithdrawalController(DoctorWithdrawalService withdrawals) {
        this.withdrawals = withdrawals;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DoctorWithdrawalResponse create(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody DoctorWithdrawalRequest request) {
        return withdrawals.create(principal.id(), idempotencyKey, request);
    }

    @GetMapping
    public PageResponse<DoctorWithdrawalResponse> history(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return withdrawals.history(principal.id(), pageable);
    }

    @GetMapping("/{withdrawalId}")
    public DoctorWithdrawalResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                        @PathVariable Long withdrawalId) {
        return withdrawals.get(principal.id(), withdrawalId);
    }
}
