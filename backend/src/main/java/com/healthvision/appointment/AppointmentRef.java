package com.healthvision.appointment;

import java.util.UUID;

public record AppointmentRef(UUID id, UUID patientId, UUID doctorId, String status) {
}
