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
import ir.ArkByte.hamyar.user.api.dto.ChangePasswordRequest;
import ir.ArkByte.hamyar.user.api.dto.UpdatePreferencesRequest;
import ir.ArkByte.hamyar.user.api.dto.UpdateProfileRequest;
import ir.ArkByte.hamyar.user.api.dto.UserDataExportResponse;
import ir.ArkByte.hamyar.user.api.dto.UserPreferencesResponse;
import ir.ArkByte.hamyar.user.api.dto.UserProfileResponse;
import ir.ArkByte.hamyar.user.service.UserService;
import jakarta.validation.Valid;

/** Own account, preferences and privacy (Sprint 2: 2.1.5-2.1.8; Sprint 3: 3.1.2-3.1.3; 4.3.1). */
@RestController
@RequestMapping("/users/me")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /** 2.1.5 (S2) - own profile; the national id is never returned. */
    @GetMapping
    public UserProfileResponse profile(@AuthenticationPrincipal HamyarPrincipal principal) {
        return userService.profile(principal.id());
    }

    /** 2.1.6 (S2) - update fullName, phone and birthDate. */
    @PutMapping
    public UserProfileResponse updateProfile(@AuthenticationPrincipal HamyarPrincipal principal,
                                             @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(principal.id(), request);
    }

    /** 3.1.2 (S3) - change the password and revoke every refresh token. */
    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal HamyarPrincipal principal,
                               @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(principal.id(), request);
    }

    /** 3.1.3 (S3) - hard delete or deactivate, per the medical footprint. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@AuthenticationPrincipal HamyarPrincipal principal) {
        userService.deleteAccount(principal.id());
    }

    /** 2.1.7 (S2) - UI preferences, defaults created on first read. */
    @GetMapping("/preferences")
    public UserPreferencesResponse preferences(@AuthenticationPrincipal HamyarPrincipal principal) {
        return userService.preferences(principal.id());
    }

    /** 2.1.8 (S2) - whole-object preference update. */
    @PutMapping("/preferences")
    public UserPreferencesResponse updatePreferences(@AuthenticationPrincipal HamyarPrincipal principal,
                                                     @Valid @RequestBody UpdatePreferencesRequest request) {
        return userService.updatePreferences(principal.id(), request);
    }

    /** 4.3.1 (S4) - the privacy export of everything the user owns. */
    @GetMapping("/data-export")
    public UserDataExportResponse dataExport(@AuthenticationPrincipal HamyarPrincipal principal) {
        return userService.dataExport(principal.id());
    }
}
