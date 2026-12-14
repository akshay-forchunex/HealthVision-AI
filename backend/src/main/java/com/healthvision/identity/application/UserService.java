package com.healthvision.identity.application;

import com.healthvision.identity.Role;
import com.healthvision.identity.UserDirectory;
import com.healthvision.identity.UserSummary;
import com.healthvision.identity.domain.UserAccount;
import com.healthvision.identity.infrastructure.RefreshTokenRepository;
import com.healthvision.identity.infrastructure.UserAccountRepository;
import com.healthvision.shared.error.BusinessRuleException;
import com.healthvision.shared.error.ConflictException;
import com.healthvision.shared.error.ResourceNotFoundException;
import com.healthvision.shared.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UserService implements UserDirectory {

	private final UserAccountRepository users;
	private final RefreshTokenRepository refreshTokens;
	private final PasswordEncoder passwordEncoder;

	UserService(UserAccountRepository users, RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder) {
		this.users = users;
		this.refreshTokens = refreshTokens;
		this.passwordEncoder = passwordEncoder;
	}

	public UserSummary create(String email, String fullName, String password, Set<Role> roles) {
		String normalized = email.strip().toLowerCase(Locale.ROOT);
		if (users.findByEmailIgnoreCase(normalized).isPresent()) {
			throw new ConflictException("A user with this email already exists.");
		}
		return users.save(new UserAccount(normalized, fullName.strip(), passwordEncoder.encode(password), roles))
				.toSummary();
	}

	public UserSummary update(UUID id, String fullName, Set<Role> roles, boolean enabled) {
		UserAccount user = require(id);
		if (id.equals(CurrentUser.id().orElse(null)) && (!enabled || !roles.contains(Role.ADMIN))) {
			throw new BusinessRuleException("You cannot disable your own account or remove your admin role.");
		}
		user.update(fullName.strip(), roles, enabled);
		if (!enabled) {
			refreshTokens.revokeAllForUser(id, Instant.now());
		}
		return user.toSummary();
	}

	public void resetPassword(UUID id, String newPassword) {
		require(id).changePasswordHash(passwordEncoder.encode(newPassword));
		refreshTokens.revokeAllForUser(id, Instant.now());
	}

	@Transactional(readOnly = true)
	public Page<UserSummary> list(Pageable pageable) {
		return users.findAll(pageable).map(UserAccount::toSummary);
	}

	@Transactional(readOnly = true)
	public boolean isEmpty() {
		return users.count() == 0;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<UserSummary> find(UUID id) {
		return users.findById(id).map(UserAccount::toSummary);
	}

	@Override
	@Transactional(readOnly = true)
	public List<UserSummary> findEnabledByRole(Role role) {
		return users.findEnabledByRole(role).stream().map(UserAccount::toSummary).toList();
	}

	private UserAccount require(UUID id) {
		return users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found"));
	}
}
