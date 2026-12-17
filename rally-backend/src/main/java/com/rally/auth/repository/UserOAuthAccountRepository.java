package com.rally.auth.repository;

import com.rally.auth.domain.OAuthProvider;
import com.rally.auth.domain.UserOAuthAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserOAuthAccountRepository extends JpaRepository<UserOAuthAccount, UUID> {

    Optional<UserOAuthAccount> findByProviderAndProviderUserId(OAuthProvider provider, String providerUserId);

    boolean existsByUserIdAndProvider(UUID userId, OAuthProvider provider);
}
