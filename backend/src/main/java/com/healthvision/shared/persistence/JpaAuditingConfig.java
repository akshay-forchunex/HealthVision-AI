package com.healthvision.shared.persistence;

import com.healthvision.shared.security.CurrentUser;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration
@EnableJpaAuditing
class JpaAuditingConfig {

	@Bean
	AuditorAware<UUID> auditorAware() {
		return CurrentUser::id;
	}
}
