package ir.ArkByte.hamyar.notification.api;

import java.util.List;

import org.springframework.http.HttpStatus;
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
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactRequest;
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.api.dto.UpdateFamilyContactRequest;
import ir.ArkByte.hamyar.notification.service.FamilyContactService;
import jakarta.validation.Valid;

/** Family contacts and their consent-based notification settings (Sprint 3: 3.3.4-3.3.8). */
@RestController
@RequestMapping("/contacts")
public class FamilyContactController {

    private final FamilyContactService familyContactService;

    public FamilyContactController(FamilyContactService familyContactService) {
        this.familyContactService = familyContactService;
    }

    /** 3.3.4 (S3) - adding a contact is the consent step. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FamilyContactResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                        @Valid @RequestBody FamilyContactRequest request) {
        return familyContactService.create(principal.id(), request);
    }

    /** 3.3.5 (S3) - list contacts with their settings. */
    @GetMapping
    public List<FamilyContactResponse> list(@AuthenticationPrincipal HamyarPrincipal principal) {
        return familyContactService.list(principal.id());
    }

    /** 3.3.6 (S3) - update; disabling revokes consent. */
    @PutMapping("/{id}")
    public FamilyContactResponse update(@AuthenticationPrincipal HamyarPrincipal principal,
                                        @PathVariable Long id,
                                        @Valid @RequestBody UpdateFamilyContactRequest request) {
        return familyContactService.update(principal.id(), id, request);
    }

    /** 3.3.7 (S3) - remove the contact. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HamyarPrincipal principal, @PathVariable Long id) {
        familyContactService.delete(principal.id(), id);
    }

    /** 3.3.8 (S3) - the simulated test notification. */
    @PostMapping("/{id}/test-notification")
    public NotificationResponse sendTestNotification(
            @AuthenticationPrincipal HamyarPrincipal principal, @PathVariable Long id) {
        return familyContactService.sendTestNotification(principal.id(), id);
    }
}
