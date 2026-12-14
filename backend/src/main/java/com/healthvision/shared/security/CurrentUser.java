package com.healthvision.shared.security;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** The signed-in user, as stated by the verified access token. */
public final class CurrentUser {

	private CurrentUser() {
	}

	public static Optional<UUID> id() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		return authentication instanceof JwtAuthenticationToken token
				? Optional.of(UUID.fromString(token.getToken().getSubject()))
				: Optional.empty();
	}

	public static UUID requireId() {
		return id().orElseThrow(() -> new IllegalStateException("No authenticated user"));
	}

	public static boolean hasRole(String role) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		return authentication != null && authentication.getAuthorities().stream()
				.anyMatch(authority -> ("ROLE_" + role).equals(authority.getAuthority()));
	}
}
