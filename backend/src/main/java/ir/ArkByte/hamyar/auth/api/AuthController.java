package ir.ArkByte.hamyar.auth.api;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import ir.ArkByte.hamyar.auth.api.dto.AuthSessionResponse;
import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.api.dto.CsrfTokenResponse;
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
@Tag(name = "Authentication", description = "Three-step registration, the password reset and "
        + "the token session. Every operation here is public except logout.")
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthCookieService authCookies;

    public AuthController(AuthService authService, AuthCookieService authCookies) {
        this.authService = authService;
        this.authCookies = authCookies;
    }

        @Operation(operationId = "getCsrfToken", summary = "Get a CSRF token",
                        description = "Returns the token required in `X-XSRF-TOKEN` for state-changing requests.")
        @ApiResponse(responseCode = "200", description = "CSRF token issued.")
        @GetMapping("/csrf")
        public CsrfTokenResponse csrfToken(@RequestAttribute("_csrf") CsrfToken csrfToken) {
                return new CsrfTokenResponse(csrfToken.getToken());
        }

    /** Step 1 of 3 (2.1.1) - request the verification code; returns the request token. */
    @Operation(operationId = "sendRegistrationCode",
            summary = "Send the registration verification code",
            description = """
                    Step 1 of the three-step registration. Mails a six-digit code to the address and
                    returns the short-lived `token` that step 2 (`/auth/register/verify-code`) must
                    present as `requestToken`. The code itself never appears in the response.

                    Public: no access token required. A new code can only be requested after the
                    cooldown of the registration scope has elapsed.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Code sent; `token` is the request token of step 2."),
            @ApiResponse(responseCode = "409",
                    description = "`BIZ-001` the address already belongs to an account, or "
                            + "`BIZ-004` a code was sent moments ago and the cooldown is still "
                            + "running."),
            @ApiResponse(responseCode = "503",
                    description = "`SRV-003` the mail provider rejected the message; the cooldown "
                            + "is released so the call can be retried.")
    })
    @PostMapping("/register/send-code")
    public OtpTokenResponse sendRegistrationCode(@Valid @RequestBody SendOtpRequest request) {
        return authService.sendRegistrationCode(request);
    }

    /** Step 2 of 3 (2.1.1) - verify the code; returns the sign-up token. */
    @Operation(operationId = "verifyRegistrationCode",
            summary = "Verify the registration code",
            description = """
                    Step 2 of the three-step registration. Exchanges the six-digit code for the
                    sign-up token that `POST /auth/register` or `POST /auth/doctor/register` must
                    carry as `signupToken`.

                    Public: no access token required. A wrong or expired code counts towards the
                    attempt limit; the sixth failure locks the flow for a while.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Code accepted; `token` is the sign-up token of step 3."),
            @ApiResponse(responseCode = "401",
                    description = "`AUTH-002` the code is wrong or expired, or the request token "
                            + "does not belong to the latest send."),
            @ApiResponse(responseCode = "409",
                    description = "`BIZ-004` too many failed attempts; a fresh code is required.")
    })
    @PostMapping("/register/verify-code")
    public OtpTokenResponse verifyRegistrationCode(@Valid @RequestBody VerifyOtpRequest request) {
        return authService.verifyRegistrationCode(request);
    }

    /** Step 3 of 3 (2.1.1) - register a patient or elderly user; sets the session cookies. */
    @Operation(operationId = "register",
            summary = "Register a patient account",
            description = """
                    Step 3 of the three-step registration. Creates the account with the role
                    `PATIENT`, the default UI preferences and a signed-in session: the access and
                    refresh tokens are sent as the HttpOnly cookies `hamyar_access_token` and
                    `hamyar_refresh_token`, never in the body.

                    Public: no access token required. The `signupToken` of step 2 is consumed, so
                    the call cannot be replayed.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201",
                    description = "Account created and signed in; both session cookies are set."),
            @ApiResponse(responseCode = "401",
                    description = "`AUTH-002` the `signupToken` is invalid, expired or already "
                            + "used."),
            @ApiResponse(responseCode = "409",
                    description = "`BIZ-001` the e-mail or the national id is already registered.")
    })
    @PostMapping("/register")
    public ResponseEntity<AuthSessionResponse> register(
            @Valid @RequestBody RegisterRequest request) {
        return session(HttpStatus.CREATED, authService.register(request));
    }

    /**
     * Step 3 of 3 (3.1.1) - register a doctor; the profile starts PENDING, so no tokens are issued
     * and the body only confirms that the admin must approve the account.
     */
    @Operation(operationId = "registerDoctor",
            summary = "Register a doctor account",
            description = """
                    Step 3 of the registration for doctors. Creates the `DOCTOR` account and its
                    profile with `verificationStatus = PENDING`; no session is issued, because the
                    profile is only usable after an admin approved it (`PATCH
                    /admin/doctors/{id}/verify`) and only then can the doctor sign in.

                    Public: no access token required. The structured `address`, when present, is
                    validated against the city table; `latitude` and `longitude` must be supplied
                    together.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201",
                    description = "Doctor account and pending profile created; nothing is signed "
                            + "in."),
            @ApiResponse(responseCode = "401",
                    description = "`AUTH-002` the `signupToken` is invalid, expired or already "
                            + "used."),
            @ApiResponse(responseCode = "404",
                    description = "`RES-001` the `specialtyId` or the address `cityId` does not "
                            + "exist."),
            @ApiResponse(responseCode = "409",
                    description = "`BIZ-001` the e-mail, the national id or the license number is "
                            + "already registered.")
    })
    @PostMapping("/doctor/register")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse registerDoctor(@Valid @RequestBody DoctorRegisterRequest request) {
        return authService.registerDoctor(request);
    }

    /** Step 1 of 3 of the password reset - request the code; returns the request token. */
    @Operation(operationId = "sendPasswordResetCode",
            summary = "Send the password-reset verification code",
            description = """
                    Step 1 of the password reset. Mails a six-digit code to an address that already
                    has an account and returns the `token` of step 2. Unlike registration, an unknown
                    address is reported as `404 RES-001`.

                    Public: no access token required.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Code sent; `token` is the request token of step 2."),
            @ApiResponse(responseCode = "404",
                    description = "`RES-001` no account uses this e-mail address."),
            @ApiResponse(responseCode = "409",
                    description = "`BIZ-004` a code was sent moments ago; the cooldown is still "
                            + "running."),
            @ApiResponse(responseCode = "503",
                    description = "`SRV-003` the mail provider rejected the message.")
    })
    @PostMapping("/password/send-code")
    public OtpTokenResponse sendPasswordResetCode(@Valid @RequestBody SendOtpRequest request) {
        return authService.sendPasswordResetCode(request);
    }

    /** Step 2 of 3 of the password reset - verify the code; returns the reset token. */
    @Operation(operationId = "verifyPasswordResetCode",
            summary = "Verify the password-reset code",
            description = """
                    Step 2 of the password reset. Exchanges the six-digit code for the reset token
                    that `POST /auth/password/reset` must carry as `token`.

                    Public: no access token required.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Code accepted; `token` is the reset token of step 3."),
            @ApiResponse(responseCode = "401",
                    description = "`AUTH-002` the code is wrong or expired, or the request token "
                            + "does not belong to the latest send."),
            @ApiResponse(responseCode = "409",
                    description = "`BIZ-004` too many failed attempts; a fresh code is required.")
    })
    @PostMapping("/password/verify-code")
    public OtpTokenResponse verifyPasswordResetCode(@Valid @RequestBody VerifyOtpRequest request) {
        return authService.verifyPasswordResetCode(request);
    }

    /** Step 3 of 3 of the password reset - store the new password. */
    @Operation(operationId = "resetPassword",
            summary = "Set a new password",
            description = """
                    Step 3 of the password reset. Stores the new password hash, clears the lock-out
                    counters and revokes every refresh token (database) and every access token
                    (Redis) of the account, so all other sessions end immediately.

                    Public: no access token required; the reset token authorises the change.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password changed."),
            @ApiResponse(responseCode = "401",
                    description = "`AUTH-002` the reset token is invalid, expired or already "
                            + "used."),
            @ApiResponse(responseCode = "404",
                    description = "`RES-001` no account uses this e-mail address.")
    })
    @PostMapping("/password/reset")
    public MessageResponse resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return authService.resetPassword(request);
    }

    /** 2.1.2 (S2) - login with the five-failure lock-out; sets the session cookies. */
    @Operation(operationId = "login",
            summary = "Sign in",
            description = """
                    Verifies the credentials and starts a session: the 15-minute access token and
                    the 7-day refresh token are sent as the HttpOnly cookies `hamyar_access_token`
                    and `hamyar_refresh_token`, and the body carries only the caller's summary and
                    the access-token lifetime.

                    Public: no access token required. Five consecutive failures lock the account
                    for 15 minutes. A doctor whose profile is not `VERIFIED` is refused here, and
                    the check runs after the password check so it never reveals that the address
                    belongs to a doctor.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Signed in; both session cookies are set."),
            @ApiResponse(responseCode = "401",
                    description = "`AUTH-001` wrong e-mail or password, `AUTH-003` the account is "
                            + "temporarily locked, or `AUTH-004` the account is disabled or its "
                            + "doctor profile is not verified.")
    })
    @PostMapping("/login")
    public ResponseEntity<AuthSessionResponse> login(@Valid @RequestBody LoginRequest request) {
        return session(HttpStatus.OK, authService.login(request));
    }

    /**
     * 2.1.3 (S2) - rotate the refresh token. The token is taken from the body when the body
     * carries one, otherwise from the HttpOnly refresh cookie.
     */
    @Operation(operationId = "refreshSession",
            summary = "Rotate the token pair",
            description = """
                    Issues a new access/refresh pair and revokes the presented refresh token
                    (rotation). The token is read from the body when the body carries one and from
                    the HttpOnly `hamyar_refresh_token` cookie otherwise; the new pair replaces both
                    cookies.

                    Public: no access token required, the refresh token is the credential.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "A fresh token pair; both session cookies are rewritten."),
            @ApiResponse(responseCode = "401",
                    description = "`AUTH-002` the refresh token is missing, invalid, expired or "
                            + "already revoked, or `AUTH-004` the account is disabled.")
    })
    @PostMapping("/refresh")
    public ResponseEntity<AuthSessionResponse> refresh(
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletRequest httpRequest) {
        String refreshToken = request != null && hasText(request.refreshToken())
                ? request.refreshToken()
                : AuthCookieService.readRefreshToken(httpRequest)
                        .orElseThrow(() -> new InvalidTokenException("توکن تازه‌سازی معتبر نیست"));
        return session(HttpStatus.OK,
                authService.refresh(new RefreshTokenRequest(refreshToken)));
    }

    /**
        * 2.1.4 (S2) - revoke the presented session and expire its cookies. Without a refresh token,
        * every access and refresh session of the account is revoked.
     */
    @Operation(operationId = "logout",
            summary = "Sign out",
            description = """
                    Revokes the authenticated access token and the presented refresh token, then
                    expires both session cookies. The access token is read from the bearer header
                    first, then the access cookie. Without a refresh token in the body or cookie,
                    every live access and refresh token of the account is revoked.

                    Requires a valid access token (`ROLE_PATIENT`, `ROLE_DOCTOR` or `ROLE_ADMIN`).
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "204",
                    description = "Session ended and its access token revoked; the token cookies are expired."),
            @ApiResponse(responseCode = "401",
                    description = "`AUTH-002` no valid access token, or the body token does not "
                            + "belong to the caller.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal HamyarPrincipal principal,
                                       @RequestBody(required = false) LogoutRequest request,
                                       HttpServletRequest httpRequest) {
        String refreshToken = request != null && hasText(request.refreshToken())
                ? request.refreshToken()
                : AuthCookieService.readRefreshToken(httpRequest).orElse(null);
        String accessToken = AuthCookieService.readPresentedAccessToken(httpRequest).orElse(null);
        List<ResponseCookie> cleared = authCookies.cleared();
        // The browser is signed out even when the service rejects the presented token: the same
        // cookies travel with the 401 body that GlobalExceptionHandler writes (LogoutCookieAdvice).
        httpRequest.setAttribute(LogoutCookieAdvice.CLEARED_COOKIES, cleared);
        ResponseEntity<Void> noContent = withCookies(
                ResponseEntity.status(HttpStatus.NO_CONTENT), cleared).build();
        authService.logout(principal.id(),
                refreshToken == null ? null : new LogoutRequest(refreshToken), accessToken);
        return noContent;
    }

    /** Stores the token pair as cookies and returns the token-free body. */
    private ResponseEntity<AuthSessionResponse> session(HttpStatus status,
                                                        AuthTokensResponse tokens) {
        return withCookies(ResponseEntity.status(status), authCookies.issue(tokens))
                .body(new AuthSessionResponse(tokens.user(), tokens.tokenType(),
                        tokens.expiresIn()));
    }

    /** Adds one {@code Set-Cookie} header per cookie, leaving the body and status alone. */
    private static ResponseEntity.BodyBuilder withCookies(ResponseEntity.BodyBuilder builder,
                                                          List<ResponseCookie> cookies) {
        for (ResponseCookie cookie : cookies) {
            builder.header(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return builder;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
