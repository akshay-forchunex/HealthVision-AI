package com.healthvision.emr;

import java.util.UUID;

public record EncounterRef(UUID id, UUID patientId, UUID doctorId, String status) {
}
