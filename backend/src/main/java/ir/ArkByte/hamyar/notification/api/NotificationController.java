package ir.ArkByte.hamyar.notification.api;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/** In-app notifications (Sprint 3: 3.3.1-3.3.3). */
@Tag(name = "Notifications", description = "The caller's in-app notification feed. One-time codes "
        + "are only ever sent by e-mail and never appear here.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** 3.3.1 (S3) - own feed, newest first. */
    @Operation(operationId = "listNotifications", summary = "List the own notifications",
            description = """
                    The caller's in-app feed, newest first, as a page envelope. Notifications are
                    created by the appointment and reminder flows and by the admin decisions on a
                    doctor profile.

                    Any authenticated role; only the caller's own notifications are returned.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200", description = "One page of the feed."))
    @GetMapping
    public PageResponse<NotificationResponse> feed(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Return only notifications that are still unread.",
                    example = "false")
            @RequestParam(defaultValue = "false") boolean unreadOnly,
                                                   @PageableDefault(size = 20, sort = "createdAt",
                                                           direction = Sort.Direction.DESC)
                                                   Pageable pageable) {
        return notificationService.feed(principal.id(), unreadOnly, pageable);
    }

    /** 3.3.2 (S3) - mark one as read. */
    @Operation(operationId = "markNotificationRead", summary = "Mark one notification as read",
            description = """
                    Sets `isRead` on one notification of the caller. Marking an already read
                    notification is not an error and keeps `isRead = true`.

                    Any authenticated role; a notification of another account is reported as not
                    found.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated notification."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such notification "
                    + "belongs to the caller.")
    })
    @PatchMapping("/{id}/read")
    public NotificationResponse markRead(@AuthenticationPrincipal HamyarPrincipal principal,
                                         @PathVariable Long id) {
        return notificationService.markRead(principal.id(), id);
    }

    /** 3.3.3 (S3) - mark all as read. */
    @Operation(operationId = "markAllNotificationsRead", summary = "Mark every notification as read",
            description = """
                    Marks the whole unread part of the caller's feed as read in one call.

                    Any authenticated role.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "204",
            description = "Everything is read; the body is empty."))
    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@AuthenticationPrincipal HamyarPrincipal principal) {
        notificationService.markAllRead(principal.id());
    }
}
