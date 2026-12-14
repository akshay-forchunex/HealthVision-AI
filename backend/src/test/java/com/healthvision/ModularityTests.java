package com.healthvision;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Fails the build on module cycles or access to another module's internals. */
class ModularityTests {

	@Test
	void moduleBoundariesAreRespected() {
		ApplicationModules.of(HealthVisionApplication.class).verify();
	}
}
