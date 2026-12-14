package com.healthvision;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Entry point. Each direct subpackage of {@code com.healthvision} is a Spring Modulith module. */
@SpringBootApplication
public class HealthVisionApplication {

	public static void main(String[] args) {
		SpringApplication.run(HealthVisionApplication.class, args);
	}
}
