package ir.ArkByte.hamyar.user.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import ir.ArkByte.hamyar.user.api.dto.ChangePasswordRequest;
import ir.ArkByte.hamyar.user.api.dto.UpdatePreferencesRequest;
import ir.ArkByte.hamyar.user.api.dto.UpdateProfileRequest;
import ir.ArkByte.hamyar.user.api.dto.UserDataExportResponse;
import ir.ArkByte.hamyar.user.api.dto.UserPreferencesResponse;
import ir.ArkByte.hamyar.user.api.dto.UserProfileResponse;
import ir.ArkByte.hamyar.user.service.UserService;
import jakarta.validation.Valid;

/** Own account, preferences and privacy (Sprint 2: 2.1.5-2.1.8; Sprint 3: 3.1.2-3.1.3; 4.3.1). */
@Tag(name = "Account", description = "The signed-in user's own profile, password, UI preferences "
        + "and privacy export. Every operation acts on the caller's own account only.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/users/me")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /** 2.1.5 (S2) - own profile; the national id is never returned. */
    @Operation(operationId = "getOwnProfile", summary = "Read the own profile",
            description = """
                    Returns the profile of the authenticated caller. The national id is never
                    returned by any endpoint.

                    Any authenticated role.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200", description = "The caller's profile."))
    @GetMapping
    public UserProfileResponse profile(@AuthenticationPrincipal HamyarPrincipal principal) {
        return userService.profile(principal.id());
    }

    /** 2.1.6 (S2) - update fullName, phone and birthDate. */
    @Operation(operationId = "updateOwnProfile", summary = "Update the own profile",
            description = """
                    Replaces `fullName`, `phone` and `birthDate` of the caller. E-mail, role and
                    national id are immutable; a `null` phone or birth date clears that value.
                    A doctor's registered profile is immutable and managed by the system, so a
                    doctor receives `403 AUTH-011`.

                    Any authenticated role except `ROLE_DOCTOR`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated profile."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` a doctor's profile "
                    + "cannot be edited by the doctor.")
    })
    @PutMapping
    public UserProfileResponse updateProfile(@AuthenticationPrincipal HamyarPrincipal principal,
                                             @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(principal.id(), request);
    }

    /** 3.1.2 (S3) - change the password and revoke every refresh token. */
    @Operation(operationId = "changePassword", summary = "Change the own password",
            description = """
                    Compares the current password and stores the new hash, then revokes every
                    refresh token and every access token of the account, so all sessions, including
                    the current one, end immediately.

                    Any authenticated role.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Password changed; all sessions "
                    + "were revoked."),
            @ApiResponse(responseCode = "401", description = "`AUTH-001` the current password is "
                    + "wrong.")
    })
    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal HamyarPrincipal principal,
                               @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(principal.id(), request);
    }

    /** 3.1.3 (S3) - hard delete or deactivate, per the medical footprint. */
    @Operation(operationId = "deleteOwnAccount", summary = "Delete or deactivate the own account",
            description = """
                    Removes the account (privacy, NFR-02). A user with no medical or booking records
                    is deleted with all of their convenience data; otherwise the account is
                    deactivated, the tokens are revoked and only the convenience data is purged, so
                    appointments, prescriptions and audit entries keep their integrity.

                    Any authenticated role. The call is idempotent in effect: the caller is signed
                    out either way.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "204", description = "Account deleted or "
            + "deactivated; all sessions are revoked."))
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@AuthenticationPrincipal HamyarPrincipal principal) {
        userService.deleteAccount(principal.id());
    }

        /** 2.1.7 (S2) - read UI preferences, returning in-memory defaults if no row exists. */
    @Operation(operationId = "getPreferences", summary = "Read the UI preferences",
            description = """
                    Returns the accessibility and reminder preferences of the caller. If no row
                    exists, default values are returned without persisting them; PUT creates the row.

                    Any authenticated role.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200", description = "The caller's preferences."))
    @GetMapping("/preferences")
    public UserPreferencesResponse preferences(@AuthenticationPrincipal HamyarPrincipal principal) {
        return userService.preferences(principal.id());
    }

    /** 2.1.8 (S2) - whole-object preference update. */
    @Operation(operationId = "updatePreferences", summary = "Replace the UI preferences",
            description = """
                    Whole-object replacement of the preferences: font size, simple mode, voice
                    output, high contrast and how many minutes before an appointment its reminder
                    fires (5 to 1440, default 60). The lead time is used for every appointment the
                    caller books from then on.

                    Any authenticated role.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200", description = "The stored preferences."))
    @PutMapping("/preferences")
    public UserPreferencesResponse updatePreferences(@AuthenticationPrincipal HamyarPrincipal principal,
                                                     @Valid @RequestBody UpdatePreferencesRequest request) {
        return userService.updatePreferences(principal.id(), request);
    }

    /** 4.3.1 (S4) - the privacy export of everything the user owns. */
    @Operation(operationId = "exportOwnData", summary = "Export everything the caller owns",
            description = """
                    The privacy export (NFR-02): profile, preferences, reminders, appointments,
                    assessments, booking proposals and notifications of the caller in one
                    document. No other account's data is included, and no token or national id is
                    part of the export.

                    Any authenticated role.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200", description = "The caller's full export."))
    @GetMapping("/data-export")
    public UserDataExportResponse dataExport(@AuthenticationPrincipal HamyarPrincipal principal) {
        return userService.dataExport(principal.id());
    }
}
