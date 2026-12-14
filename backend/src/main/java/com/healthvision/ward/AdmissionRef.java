package com.healthvision.ward;

import java.util.UUID;

public record AdmissionRef(UUID id, UUID patientId, String status, String bedLabel) {
}
