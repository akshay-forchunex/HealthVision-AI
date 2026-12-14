package com.healthvision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class SecurityIntegrationTest extends IntegrationTest {

	@Test
	void isReadyWhenBothDatabasesAreReachable() throws Exception {
		mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	void rejectsAnonymousAndWrongRole() throws Exception {
		mvc.perform(get("/api/v1/users")).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		mvc.perform(auth(get("/api/v1/users"), tokenFor("NURSE"))).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		mvc.perform(auth(get("/api/v1/users"), adminToken())).andExpect(status().isOk());
	}

	@Test
	void replayedRefreshTokenEndsTheSession() throws Exception {
		Cookie first = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(ADMIN_EMAIL, PASSWORD)))
				.andReturn().getResponse().getCookie("hv_refresh");
		assertThat(first).isNotNull();
		assertThat(first.isHttpOnly()).isTrue();

		Cookie second = mvc.perform(post("/api/v1/auth/refresh").cookie(first)).andExpect(status().isOk())
				.andReturn().getResponse().getCookie("hv_refresh");
		mvc.perform(post("/api/v1/auth/refresh").cookie(first)).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/v1/auth/refresh").cookie(second)).andExpect(status().isUnauthorized());
	}

	@Test
	void locksTheAccountAfterFiveWrongPasswords() throws Exception {
		String email = "lock-" + UUID.randomUUID() + "@test.local";
		createUser(email, "NURSE");
		for (int attempt = 0; attempt < 5; attempt++) {
			login401(email, "wrong-password-000");
		}
		login401(email, PASSWORD);
	}

	private void login401(String email, String password) throws Exception {
		mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
				.andExpect(status().isUnauthorized());
	}
}
