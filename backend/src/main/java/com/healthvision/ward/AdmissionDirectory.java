package com.healthvision.ward;

import java.util.UUID;

/** What other modules may ask about admissions. */
public interface AdmissionDirectory {

	AdmissionRef require(UUID admissionId);

	/** Throws unless the patient is still admitted. */
	AdmissionRef requireActive(UUID admissionId);
}
