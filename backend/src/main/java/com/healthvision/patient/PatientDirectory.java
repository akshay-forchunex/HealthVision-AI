package com.healthvision.patient;

import java.util.List;
import java.util.UUID;

/** What other modules may ask about patients. */
public interface PatientDirectory {

	PatientSummary require(UUID patientId);

	/** Substances the patient is recorded as allergic to. */
	List<String> allergySubstances(UUID patientId);

	/** Throws unless the signed-in user is staff, or is this patient. */
	void requireAccess(UUID patientId);
}
