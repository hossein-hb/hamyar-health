package ir.ArkByte.hamyar.auth.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.api.dto.DoctorRegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.LoginRequest;
import ir.ArkByte.hamyar.auth.api.dto.LogoutRequest;
import ir.ArkByte.hamyar.auth.api.dto.RefreshTokenRequest;
import ir.ArkByte.hamyar.auth.api.dto.RegisterRequest;
import ir.ArkByte.hamyar.auth.service.AuthService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import jakarta.validation.Valid;

/** Registration and session endpoints (Sprint 2: 2.1.1-2.1.4; Sprint 3: 3.1.1). */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** 2.1.1 (S2) - register a patient or elderly user; returns tokens. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthTokensResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    /** 3.1.1 (S3) - register a doctor; the profile starts PENDING. */
    @PostMapping("/doctor/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthTokensResponse registerDoctor(@Valid @RequestBody DoctorRegisterRequest request) {
        return authService.registerDoctor(request);
    }

    /** 2.1.2 (S2) - login with the five-failure lock-out. */
    @PostMapping("/login")
    public AuthTokensResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /** 2.1.3 (S2) - rotate the refresh token. */
    @PostMapping("/refresh")
    public AuthTokensResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return authService.refresh(request);
    }

    /**
     * 2.1.4 (S2) - revoke the presented refresh token; an absent body revokes every live token of
     * the account.
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal HamyarPrincipal principal,
                       @RequestBody(required = false) LogoutRequest request) {
        authService.logout(principal.id(), request);
    }
}
