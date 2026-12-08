package com.lifevault.controller;

import com.lifevault.dto.document.ExpiryReminderEnabledRequest;
import com.lifevault.dto.document.ExpiryReminderRequest;
import com.lifevault.dto.document.ExpiryReminderResponse;
import com.lifevault.security.AuthPrincipal;
import com.lifevault.service.ExpiryReminderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/expiry-reminders")
public class ExpiryReminderController {

    private final ExpiryReminderService reminderService;

    public ExpiryReminderController(ExpiryReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @GetMapping
    public List<ExpiryReminderResponse> list(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(required = false) String documentId
    ) {
        return reminderService.list(principal.userId(), documentId);
    }

    @PostMapping("/documents/{documentId}")
    public ResponseEntity<ExpiryReminderResponse> create(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String documentId,
            @Valid @RequestBody ExpiryReminderRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                reminderService.create(principal.userId(), documentId, request.daysBeforeExpiry())
        );
    }

    @PatchMapping("/{reminderId}")
    public ExpiryReminderResponse setEnabled(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String reminderId,
            @Valid @RequestBody ExpiryReminderEnabledRequest request
    ) {
        return reminderService.setEnabled(principal.userId(), reminderId, request.enabled());
    }

    @DeleteMapping("/{reminderId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String reminderId
    ) {
        reminderService.delete(principal.userId(), reminderId);
        return ResponseEntity.noContent().build();
    }
}
