package com.healthvision.shared.web;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Builds authenticated clients for the Python services. */
@Component
public class AiServices {

	private final String token;

	AiServices(@Value("${healthvision.services.token:}") String token) {
		this.token = token;
	}

	public RestClient client(String baseUrl, Duration timeout) {
		// HTTP/1.1: uvicorn does not speak HTTP/2, and the upgrade attempt can lose request bodies.
		var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
				.version(HttpClient.Version.HTTP_1_1)
				.connectTimeout(Duration.ofSeconds(3))
				.build());
		factory.setReadTimeout(timeout);
		return RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
				.defaultHeader("X-Service-Token", token).build();
	}
}
