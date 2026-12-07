package com.rally.auth;

import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.UserRepository;
import com.rally.auth.service.AuthService;
import com.rally.profile.service.ProfileService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class AuthTransactionRollbackTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private ProfileService profileService;

    @Test
    @DisplayName("Should roll back user creation if initial profile creation fails")
    void registerRollsBackUserWhenProfileFails() {
        when(profileService.createInitialProfile(any(), anyString()))
                .thenThrow(new IllegalStateException("Simulated profile creation failure"));

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("rollback@example.com", "StrongPass123", "Rollback User")))
                .isInstanceOf(IllegalStateException.class);

        assertThat(userRepository.existsByEmail("rollback@example.com")).isFalse();
    }
}
