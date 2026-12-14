package com.healthvision.appointment;

import java.util.UUID;

/** Lets the clinical record drive the consultation states of an appointment. */
public interface AppointmentWorkflow {

	AppointmentRef startConsultation(UUID appointmentId);

	void completeConsultation(UUID appointmentId);
}
