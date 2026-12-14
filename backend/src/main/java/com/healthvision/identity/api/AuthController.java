package com.healthvision.identity.api;

import com.healthvision.identity.UserSummary;
import com.healthvision.identity.application.AuthService;
import com.healthvision.identity.application.UserService;
import com.healthvision.shared.error.UnauthorizedException;
import com.healthvision.shared.security.CurrentUser;
import com.healthvision.shared.security.SecurityProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

	private static final String COOKIE = "hv_refresh";

	private final AuthService auth;
	private final UserService users;
	private final SecurityProperties properties;

	AuthController(AuthService auth, UserService users, SecurityProperties properties) {
		this.auth = auth;
		this.users = users;
		this.properties = properties;
	}

	record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {
	}

	record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min = 12, max = 72) String newPassword) {
	}

	record TokenResponse(String accessToken, long expiresIn, UserSummary user) {
	}

	@PostMapping("/login")
	ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
		return respond(auth.login(request.email(), request.password()));
	}

	@PostMapping("/refresh")
	ResponseEntity<TokenResponse> refresh(@CookieValue(name = COOKIE, required = false) String token) {
		if (token == null) {
			throw new UnauthorizedException("Sign in to continue.");
		}
		return respond(auth.refresh(token));
	}

	@PostMapping("/logout")
	ResponseEntity<Void> logout(@CookieValue(name = COOKIE, required = false) String token) {
		if (token != null) {
			auth.logout(token);
		}
		return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
	}

	@GetMapping("/me")
	UserSummary me() {
		return users.find(CurrentUser.requireId())
				.orElseThrow(() -> new UnauthorizedException("Sign in to continue."));
	}

	@PostMapping("/change-password")
	ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
		auth.changePassword(CurrentUser.requireId(), request.currentPassword(), request.newPassword());
		return ResponseEntity.noContent().build();
	}

	private ResponseEntity<TokenResponse> respond(AuthService.Session session) {
		return ResponseEntity.ok()
				.header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), properties.refreshTokenTtl()))
				.body(new TokenResponse(session.accessToken(), session.expiresInSeconds(), session.user()));
	}

	private String cookie(String value, Duration maxAge) {
		return ResponseCookie.from(COOKIE, value)
				.httpOnly(true)
				.secure(properties.secureCookie())
				.sameSite("Strict")
				.path("/api/v1/auth")
				.maxAge(maxAge)
				.build()
				.toString();
	}
}
