package com.healthvision.identity.application;

import com.healthvision.identity.UserSummary;
import com.healthvision.identity.domain.RefreshToken;
import com.healthvision.identity.domain.UserAccount;
import com.healthvision.identity.infrastructure.RefreshTokenRepository;
import com.healthvision.identity.infrastructure.UserAccountRepository;
import com.healthvision.shared.error.ApiException;
import com.healthvision.shared.error.BusinessRuleException;
import com.healthvision.shared.error.UnauthorizedException;
import com.healthvision.shared.security.SecurityProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Failed logins and token revocations must be committed even though an exception follows. */
@Service
@Transactional(noRollbackFor = ApiException.class)
public class AuthService {

	private static final String BAD_CREDENTIALS = "Invalid email or password.";
	private static final String SESSION_EXPIRED = "Your session has expired. Sign in again.";

	private final UserAccountRepository users;
	private final RefreshTokenRepository refreshTokens;
	private final PasswordEncoder passwordEncoder;
	private final JwtEncoder jwtEncoder;
	private final SecurityProperties properties;
	private final SecureRandom random = new SecureRandom();
	private final String dummyHash;

	AuthService(UserAccountRepository users, RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder,
			JwtEncoder jwtEncoder, SecurityProperties properties) {
		this.users = users;
		this.refreshTokens = refreshTokens;
		this.passwordEncoder = passwordEncoder;
		this.jwtEncoder = jwtEncoder;
		this.properties = properties;
		this.dummyHash = passwordEncoder.encode("timing-equaliser");
	}

	public record Session(String accessToken, long expiresInSeconds, String refreshToken, UserSummary user) {
	}

	public Session login(String email, String password) {
		Instant now = Instant.now();
		UserAccount user = users.findByEmailIgnoreCase(email.strip()).orElse(null);
		// Always run the hash check so that unknown emails take as long as wrong passwords.
		boolean matches = passwordEncoder.matches(password, user == null ? dummyHash : user.getPasswordHash());
		if (user == null || !user.isEnabled() || user.isLocked(now)) {
			throw new UnauthorizedException(BAD_CREDENTIALS);
		}
		if (!matches) {
			user.recordFailedLogin(now);
			throw new UnauthorizedException(BAD_CREDENTIALS);
		}
		user.recordSuccessfulLogin();
		return issue(user, UUID.randomUUID(), now);
	}

	public Session refresh(String refreshToken) {
		Instant now = Instant.now();
		RefreshToken stored = refreshTokens.findByTokenHash(hash(refreshToken))
				.orElseThrow(() -> new UnauthorizedException(SESSION_EXPIRED));
		if (stored.isRevoked()) {
			// A rotated token was replayed, so assume it was stolen and end the whole session.
			refreshTokens.revokeFamily(stored.getFamilyId(), now);
			throw new UnauthorizedException(SESSION_EXPIRED);
		}
		UserAccount user = users.findById(stored.getUserId()).filter(UserAccount::isEnabled).orElse(null);
		if (stored.isExpired(now) || user == null) {
			throw new UnauthorizedException(SESSION_EXPIRED);
		}
		stored.revoke(now);
		return issue(user, stored.getFamilyId(), now);
	}

	public void logout(String refreshToken) {
		refreshTokens.findByTokenHash(hash(refreshToken))
				.ifPresent(token -> refreshTokens.revokeFamily(token.getFamilyId(), Instant.now()));
	}

	public void changePassword(UUID userId, String currentPassword, String newPassword) {
		UserAccount user = users.findById(userId).orElseThrow(() -> new UnauthorizedException(SESSION_EXPIRED));
		if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
			throw new BusinessRuleException("The current password is wrong.");
		}
		user.changePasswordHash(passwordEncoder.encode(newPassword));
		refreshTokens.revokeAllForUser(userId, Instant.now());
	}

	private Session issue(UserAccount user, UUID familyId, Instant now) {
		UserSummary summary = user.toSummary();
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer("healthvision")
				.subject(summary.id().toString())
				.issuedAt(now)
				.expiresAt(now.plus(properties.accessTokenTtl()))
				.claim("roles", summary.roles().stream().map(Enum::name).sorted().toList())
				.build();
		String accessToken = jwtEncoder
				.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();

		byte[] bytes = new byte[32];
		random.nextBytes(bytes);
		String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		refreshTokens.save(new RefreshToken(summary.id(), hash(refreshToken), familyId,
				now.plus(properties.refreshTokenTtl())));
		return new Session(accessToken, properties.accessTokenTtl().toSeconds(), refreshToken, summary);
	}

	private static String hash(String token) {
		try {
			return HexFormat.of().formatHex(
					MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}
}
