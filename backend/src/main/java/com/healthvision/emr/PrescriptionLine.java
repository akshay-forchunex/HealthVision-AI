package com.healthvision.emr;

import java.util.UUID;

/** {@code medicineId} is null for medicines the pharmacy does not stock. */
public record PrescriptionLine(UUID id, UUID medicineId, String medicineName, String dosage, String frequency,
		int durationDays, int quantity) {
}
