package com.healthvision.patient;

import java.time.LocalDate;
import java.util.UUID;

public record PatientSummary(UUID id, String mrn, String fullName, LocalDate dateOfBirth, String gender,
		boolean monitoringConsent) {
}
