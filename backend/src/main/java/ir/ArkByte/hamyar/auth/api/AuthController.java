package ir.ArkByte.hamyar.auth.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.auth.api.dto.AuthSessionResponse;
import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.api.dto.DoctorRegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.LoginRequest;
import ir.ArkByte.hamyar.auth.api.dto.LogoutRequest;
import ir.ArkByte.hamyar.auth.api.dto.MessageResponse;
import ir.ArkByte.hamyar.auth.api.dto.OtpTokenResponse;
import ir.ArkByte.hamyar.auth.api.dto.RefreshTokenRequest;
import ir.ArkByte.hamyar.auth.api.dto.RegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.ResetPasswordRequest;
import ir.ArkByte.hamyar.auth.api.dto.SendOtpRequest;
import ir.ArkByte.hamyar.auth.api.dto.VerifyOtpRequest;
import ir.ArkByte.hamyar.auth.service.AuthCookieService;
import ir.ArkByte.hamyar.auth.service.AuthService;
import ir.ArkByte.hamyar.common.exception.InvalidTokenException;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/**
 * Registration, password reset and session endpoints (Sprint 2: 2.1.1-2.1.4; Sprint 3: 3.1.1).
 *
 * <p>Registration is three steps: {@code register/send-code} mails a code to the address,
 * {@code register/verify-code} exchanges the matching code for a short-lived token, and
 * {@code register} (or {@code doctor/register}) writes the account once that token is presented.
 * The password reset repeats the same shape under {@code password/}.</p>
 *
 * <p>Whenever a session is created (register, login and refresh), the access and refresh tokens
 * leave the server as HttpOnly cookies, never in the JSON body. The refresh endpoint and the
 * logout accept the refresh token either as a cookie or from the body.</p>
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthCookieService authCookies;

    public AuthController(AuthService authService, AuthCookieService authCookies) {
        this.authService = authService;
        this.authCookies = authCookies;
    }

    /** Step 1 of 3 (2.1.1) - request the verification code; returns the request token. */
    @PostMapping("/register/send-code")
    public OtpTokenResponse sendRegistrationCode(@Valid @RequestBody SendOtpRequest request) {
        return authService.sendRegistrationCode(request);
    }

    /** Step 2 of 3 (2.1.1) - verify the code; returns the sign-up token. */
    @PostMapping("/register/verify-code")
    public OtpTokenResponse verifyRegistrationCode(@Valid @RequestBody VerifyOtpRequest request) {
        return authService.verifyRegistrationCode(request);
    }

    /** Step 3 of 3 (2.1.1) - register a patient or elderly user; sets the session cookies. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthSessionResponse register(@Valid @RequestBody RegisterRequest request,
                                        HttpServletResponse response) {
        return session(authService.register(request), response);
    }

    /**
     * Step 3 of 3 (3.1.1) - register a doctor; the profile starts PENDING, so no tokens are issued
     * and the body only confirms that the admin must approve the account.
     */
    @PostMapping("/doctor/register")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse registerDoctor(@Valid @RequestBody DoctorRegisterRequest request) {
        return authService.registerDoctor(request);
    }

    /** Step 1 of 3 of the password reset - request the code; returns the request token. */
    @PostMapping("/password/send-code")
    public OtpTokenResponse sendPasswordResetCode(@Valid @RequestBody SendOtpRequest request) {
        return authService.sendPasswordResetCode(request);
    }

    /** Step 2 of 3 of the password reset - verify the code; returns the reset token. */
    @PostMapping("/password/verify-code")
    public OtpTokenResponse verifyPasswordResetCode(@Valid @RequestBody VerifyOtpRequest request) {
        return authService.verifyPasswordResetCode(request);
    }

    /** Step 3 of 3 of the password reset - store the new password. */
    @PostMapping("/password/reset")
    public MessageResponse resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return authService.resetPassword(request);
    }

    /** 2.1.2 (S2) - login with the five-failure lock-out; sets the session cookies. */
    @PostMapping("/login")
    public AuthSessionResponse login(@Valid @RequestBody LoginRequest request,
                                     HttpServletResponse response) {
        return session(authService.login(request), response);
    }

    /**
     * 2.1.3 (S2) - rotate the refresh token. The token is taken from the body when the body
     * carries one, otherwise from the HttpOnly refresh cookie.
     */
    @PostMapping("/refresh")
    public AuthSessionResponse refresh(@RequestBody(required = false) RefreshTokenRequest request,
                                       HttpServletRequest httpRequest,
                                       HttpServletResponse response) {
        String refreshToken = request != null && hasText(request.refreshToken())
                ? request.refreshToken()
                : AuthCookieService.readRefreshToken(httpRequest)
                        .orElseThrow(() -> new InvalidTokenException("توکن تازه‌سازی معتبر نیست"));
        return session(authService.refresh(new RefreshTokenRequest(refreshToken)), response);
    }

    /**
     * 2.1.4 (S2) - revoke the presented refresh token and expire the session cookies. An absent
     * body and cookie revokes every live token of the account.
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal HamyarPrincipal principal,
                       @RequestBody(required = false) LogoutRequest request,
                       HttpServletRequest httpRequest, HttpServletResponse response) {
        String refreshToken = request != null && hasText(request.refreshToken())
                ? request.refreshToken()
                : AuthCookieService.readRefreshToken(httpRequest).orElse(null);
        // The browser is signed out even when the presented token turns out to be stale.
        authCookies.clearTokens(response);
        authService.logout(principal.id(),
                refreshToken == null ? null : new LogoutRequest(refreshToken));
    }

    /** Stores the token pair as cookies and returns the token-free body. */
    private AuthSessionResponse session(AuthTokensResponse tokens, HttpServletResponse response) {
        authCookies.writeTokens(response, tokens);
        return new AuthSessionResponse(tokens.user(), tokens.tokenType(), tokens.expiresIn());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
