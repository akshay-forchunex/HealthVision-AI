package com.healthvision.emr;

import java.util.List;
import java.util.UUID;

/** What other modules may ask of the clinical record. */
public interface ClinicalRecords {

	EncounterRef requireEncounter(UUID encounterId);

	UUID patientOfPrescription(UUID prescriptionId);

	List<PrescriptionLine> linesOf(UUID prescriptionId);

	/** Fails unless the prescription is still active, so it can be dispensed only once. */
	void markDispensed(UUID prescriptionId);

	/** Plain-text history of one patient, for summaries. The caller must have checked access. */
	String historyOf(UUID patientId);
}
