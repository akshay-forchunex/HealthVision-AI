package com.healthvision.identity.domain;

import com.healthvision.identity.Role;
import com.healthvision.identity.UserSummary;
import com.healthvision.shared.persistence.AuditableEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;

@Entity
@Table(name = "users")
public class UserAccount extends AuditableEntity {

	private static final int MAX_FAILED_ATTEMPTS = 5;
	private static final Duration LOCK_DURATION = Duration.ofMinutes(15);

	@Column(nullable = false)
	private String email;

	@Column(nullable = false)
	private String fullName;

	@Column(nullable = false)
	private String passwordHash;

	private boolean enabled = true;

	private int failedAttempts;

	private Instant lockedUntil;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
	@Column(name = "role")
	@Enumerated(EnumType.STRING)
	private Set<Role> roles = EnumSet.noneOf(Role.class);

	protected UserAccount() {
	}

	public UserAccount(String email, String fullName, String passwordHash, Set<Role> roles) {
		this.email = email;
		this.fullName = fullName;
		this.passwordHash = passwordHash;
		this.roles.addAll(roles);
	}

	public boolean isLocked(Instant now) {
		return lockedUntil != null && lockedUntil.isAfter(now);
	}

	public void recordFailedLogin(Instant now) {
		if (++failedAttempts >= MAX_FAILED_ATTEMPTS) {
			lockedUntil = now.plus(LOCK_DURATION);
			failedAttempts = 0;
		}
	}

	public void recordSuccessfulLogin() {
		failedAttempts = 0;
		lockedUntil = null;
	}

	public void update(String newFullName, Set<Role> newRoles, boolean newEnabled) {
		this.fullName = newFullName;
		this.enabled = newEnabled;
		this.roles.clear();
		this.roles.addAll(newRoles);
	}

	public void changePasswordHash(String newHash) {
		this.passwordHash = newHash;
		recordSuccessfulLogin();
	}

	public UserSummary toSummary() {
		return new UserSummary(getId(), email, fullName, Set.copyOf(roles), enabled);
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public boolean isEnabled() {
		return enabled;
	}
}
