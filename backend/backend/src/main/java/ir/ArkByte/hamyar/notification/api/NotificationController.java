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

/** In-app notifications (Sprint 3: 3.3.1-3.3.3). */
@RestController
@RequestMapping("/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** 3.3.1 (S3) - own feed, newest first. */
    @GetMapping
    public PageResponse<NotificationResponse> feed(@AuthenticationPrincipal HamyarPrincipal principal,
                                                   @RequestParam(defaultValue = "false") boolean unreadOnly,
                                                   @PageableDefault(size = 20, sort = "createdAt",
                                                           direction = Sort.Direction.DESC)
                                                   Pageable pageable) {
        return notificationService.feed(principal.id(), unreadOnly, pageable);
    }

    /** 3.3.2 (S3) - mark one as read. */
    @PatchMapping("/{id}/read")
    public NotificationResponse markRead(@AuthenticationPrincipal HamyarPrincipal principal,
                                         @PathVariable Long id) {
        return notificationService.markRead(principal.id(), id);
    }

    /** 3.3.3 (S3) - mark all as read. */
    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@AuthenticationPrincipal HamyarPrincipal principal) {
        notificationService.markAllRead(principal.id());
    }
}
