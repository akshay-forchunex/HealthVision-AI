package com.healthvision.doctor;

import java.math.BigDecimal;
import java.util.UUID;

public record DoctorSummary(UUID id, UUID userId, String fullName, String specialty, BigDecimal consultationFee,
		boolean active) {
}
