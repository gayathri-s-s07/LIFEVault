package com.lifevault.service;

import com.lifevault.entity.UserProfile;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.UserProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserProfileServiceTest {

    @Mock
    private UserProfileRepository profileRepository;

    @InjectMocks
    private UserProfileService profileService;

    @Test
    void updatesOnlyTheRequestedUsersDisplayName() {
        UserProfile profile = new UserProfile("owner-id", "Old Name");
        when(profileRepository.findById("owner-id")).thenReturn(Optional.of(profile));
        when(profileRepository.save(profile)).thenReturn(profile);

        assertEquals("New Name", profileService.updateDisplayName("owner-id", "  New Name  "));

        assertEquals("New Name", profile.getDisplayName());
        verify(profileRepository).save(profile);
    }

    @Test
    void rejectsMissingProfiles() {
        when(profileRepository.findById("missing-id")).thenReturn(Optional.empty());

        assertThrows(ApiException.class, () -> profileService.updateDisplayName("missing-id", "Name"));
    }
}
