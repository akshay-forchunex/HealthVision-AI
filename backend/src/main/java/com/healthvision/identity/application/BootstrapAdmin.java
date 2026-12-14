package com.healthvision.identity.application;

import com.healthvision.identity.Role;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates the first administrator from the environment, only while there are no users at all. */
@Component
class BootstrapAdmin implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(BootstrapAdmin.class);

	private final UserService users;
	private final String email;
	private final String password;

	BootstrapAdmin(UserService users, @Value("${healthvision.bootstrap-admin.email:}") String email,
			@Value("${healthvision.bootstrap-admin.password:}") String password) {
		this.users = users;
		this.email = email;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (!users.isEmpty()) {
			return;
		}
		if (email.isBlank() || password.length() < 12) {
			log.warn("No users exist. Set BOOTSTRAP_ADMIN_EMAIL and a BOOTSTRAP_ADMIN_PASSWORD of 12+ characters.");
			return;
		}
		users.create(email, "System Administrator", password, Set.of(Role.ADMIN));
		log.info("Created the first administrator account.");
	}
}
