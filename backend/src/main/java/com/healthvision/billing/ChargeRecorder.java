package com.healthvision.billing;

import java.math.BigDecimal;
import java.util.UUID;

/** How other modules bill for what they did. Recording the same source twice has no effect. */
public interface ChargeRecorder {

	void charge(UUID patientId, String sourceType, UUID sourceId, String description, BigDecimal amount);
}
