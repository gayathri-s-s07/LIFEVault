package com.lifevault.service;

import com.lifevault.entity.UserProfile;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.UserProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserProfileService {

    private final UserProfileRepository profileRepository;

    public UserProfileService(UserProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    @Transactional
    public String updateDisplayName(String userId, String displayName) {
        UserProfile profile = profileRepository.findById(userId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.CONFLICT,
                        "PROFILE_MISSING",
                        "The account profile is unavailable."
                ));
        profile.updateDisplayName(displayName.strip());
        profileRepository.save(profile);
        return profile.getDisplayName();
    }
}
