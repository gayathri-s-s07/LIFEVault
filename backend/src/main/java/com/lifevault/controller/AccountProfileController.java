package com.lifevault.controller;

import com.lifevault.dto.account.ProfileResponse;
import com.lifevault.dto.account.ProfileUpdateRequest;
import com.lifevault.security.AuthPrincipal;
import com.lifevault.service.UserProfileService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/account/profile")
public class AccountProfileController {

    private final UserProfileService profileService;

    public AccountProfileController(UserProfileService profileService) {
        this.profileService = profileService;
    }

    @PatchMapping
    public ProfileResponse update(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody ProfileUpdateRequest request
    ) {
        return new ProfileResponse(profileService.updateDisplayName(principal.userId(), request.displayName()));
    }
}
