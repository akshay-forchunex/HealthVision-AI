package com.healthvision;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Full-application tests against real databases. Uses throwaway servers named by HV_IT_POSTGRES_URL
 * and HV_IT_MONGO_URI when set (see scripts/test-with-local-db.ps1), otherwise Testcontainers.
 * Skipped when neither is available. Never point these variables at a database you care about.
 */
@EnabledIf("com.healthvision.IntegrationTest#databasesAvailable")
@SpringBootTest(properties = {
		"healthvision.security.jwt-secret=integration-test-secret-0123456789abcdef",
		"healthvision.bootstrap-admin.email=admin@test.local",
		"healthvision.bootstrap-admin.password=integration-admin-pass" })
@AutoConfigureMockMvc
public abstract class IntegrationTest {

	protected static final String ADMIN_EMAIL = "admin@test.local";
	protected static final String PASSWORD = "integration-admin-pass";

	@Autowired
	protected MockMvc mvc;

	static boolean databasesAvailable() {
		return System.getenv("HV_IT_POSTGRES_URL") != null || DockerClientFactory.instance().isDockerAvailable();
	}

	@DynamicPropertySource
	static void databases(DynamicPropertyRegistry registry) {
		String url = System.getenv("HV_IT_POSTGRES_URL");
		if (url != null) {
			registry.add("spring.datasource.url", () -> url);
			registry.add("spring.datasource.username", () -> System.getenv("HV_IT_POSTGRES_USER"));
			registry.add("spring.datasource.password", () -> "unused");
			registry.add("spring.mongodb.uri", () -> System.getenv("HV_IT_MONGO_URI"));
		}
		else {
			registry.add("spring.datasource.url", () -> Containers.POSTGRES.getJdbcUrl());
			registry.add("spring.datasource.username", () -> Containers.POSTGRES.getUsername());
			registry.add("spring.datasource.password", () -> Containers.POSTGRES.getPassword());
			registry.add("spring.mongodb.uri", () -> Containers.MONGO.getReplicaSetUrl("healthvision"));
		}
	}

	/** Image tags match infra/docker-compose.yml. */
	private static final class Containers {
		static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");
		static final MongoDBContainer MONGO = new MongoDBContainer("mongo:8.0");

		static {
			POSTGRES.start();
			MONGO.start();
		}
	}

	protected String login(String email, String password) throws Exception {
		String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.accessToken");
	}

	protected String adminToken() throws Exception {
		return login(ADMIN_EMAIL, PASSWORD);
	}

	/** Creates a fresh user with the role and returns an access token for it. */
	protected String tokenFor(String role) throws Exception {
		String email = role.toLowerCase() + "-" + UUID.randomUUID() + "@test.local";
		createUser(email, role);
		return login(email, PASSWORD);
	}

	protected String createUser(String email, String role) throws Exception {
		String body = mvc.perform(json(post("/api/v1/users"), adminToken(),
				"{\"email\":\"%s\",\"fullName\":\"Test %s\",\"password\":\"%s\",\"roles\":[\"%s\"]}"
						.formatted(email, role, PASSWORD, role)))
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.id");
	}

	protected static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
		return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
	}

	protected static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token,
			String body) {
		return auth(request, token).contentType(MediaType.APPLICATION_JSON).content(body);
	}
}
