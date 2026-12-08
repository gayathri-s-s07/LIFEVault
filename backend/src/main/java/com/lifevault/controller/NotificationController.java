package com.lifevault.controller;

import com.lifevault.dto.document.NotificationResponse;
import com.lifevault.security.AuthPrincipal;
import com.lifevault.service.VaultNotificationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final VaultNotificationService notificationService;

    public NotificationController(VaultNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public List<NotificationResponse> list(@AuthenticationPrincipal AuthPrincipal principal) {
        return notificationService.list(principal.userId());
    }

    @GetMapping("/unread-count")
    public long unreadCount(@AuthenticationPrincipal AuthPrincipal principal) {
        return notificationService.unreadCount(principal.userId());
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markRead(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String notificationId
    ) {
        return notificationService.markRead(principal.userId(), notificationId);
    }
}
