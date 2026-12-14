package com.healthvision.shared.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("healthvision.security")
public record SecurityProperties(String jwtSecret, Duration accessTokenTtl, Duration refreshTokenTtl,
		boolean secureCookie) {

	public SecurityProperties {
		if (jwtSecret == null || jwtSecret.length() < 32 || jwtSecret.startsWith("${")) {
			throw new IllegalStateException("JWT_SECRET must be set to at least 32 characters");
		}
	}
}
