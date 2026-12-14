package com.healthvision.emr;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.appointment.AppointmentRef;
import com.healthvision.appointment.AppointmentWorkflow;
import com.healthvision.billing.ChargeRecorder;
import com.healthvision.doctor.DoctorDirectory;
import com.healthvision.doctor.DoctorSummary;
import com.healthvision.patient.PatientDirectory;
import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.error.BusinessRuleException;
import com.healthvision.shared.security.CurrentUser;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class EmrService implements ClinicalRecords {

	private final Db db;
	private final AppointmentWorkflow appointments;
	private final DoctorDirectory doctors;
	private final PatientDirectory patients;
	private final ChargeRecorder billing;
	private final AuditLog audit;

	EmrService(Db db, AppointmentWorkflow appointments, DoctorDirectory doctors, PatientDirectory patients,
			ChargeRecorder billing, AuditLog audit) {
		this.db = db;
		this.appointments = appointments;
		this.doctors = doctors;
		this.patients = patients;
		this.billing = billing;
		this.audit = audit;
	}

	UUID startFromAppointment(UUID appointmentId, String complaint) {
		AppointmentRef appointment = appointments.startConsultation(appointmentId);
		return open(appointment.patientId(), appointment.doctorId(), appointmentId, complaint);
	}

	/** An encounter without a booking, such as a ward round. Only for the signed-in doctor. */
	UUID startDirect(UUID patientId, String complaint) {
		patients.require(patientId);
		return open(patientId, ownDoctorProfile().id(), null, complaint);
	}

	private UUID open(UUID patientId, UUID doctorId, UUID appointmentId, String complaint) {
		UUID id = db.insert("""
				insert into encounters (patient_id, doctor_id, appointment_id, chief_complaint)
				values (:patient, :doctor, :appointment, :complaint) returning id""",
				params("patient", patientId, "doctor", doctorId, "appointment", appointmentId, "complaint", complaint));
		audit.record("OPEN", "ENCOUNTER", id);
		return id;
	}

	void close(UUID encounterId) {
		EncounterRef encounter = requireOwnOpen(encounterId);
		db.update("update encounters set status = 'CLOSED', closed_at = now() where id = :id", params("id", encounterId));
		db.find(UUID.class, "select appointment_id from encounters where id = :id and appointment_id is not null",
				params("id", encounterId)).ifPresent(appointmentId -> {
					appointments.completeConsultation(appointmentId);
					DoctorSummary doctor = doctors.require(encounter.doctorId());
					billing.charge(encounter.patientId(), "CONSULTATION", encounterId,
							"Consultation with " + doctor.fullName(), doctor.consultationFee());
				});
		audit.record("CLOSE", "ENCOUNTER", encounterId);
	}

	UUID prescribe(UUID encounterId, List<EmrController.PrescriptionItemRequest> items, boolean overrideAllergy) {
		EncounterRef encounter = requireOwnOpen(encounterId);
		List<String> allergies = patients.allergySubstances(encounter.patientId());
		for (var item : items) {
			String name = item.medicineName().toLowerCase(Locale.ROOT);
			for (String substance : allergies) {
				if (name.contains(substance.toLowerCase(Locale.ROOT))) {
					if (!overrideAllergy) {
						throw new BusinessRuleException("Allergy warning: the patient is allergic to " + substance
								+ ". Tick 'override allergy warning' to prescribe anyway.");
					}
					audit.record("ALLERGY_OVERRIDE", "ENCOUNTER", encounterId);
				}
			}
		}
		UUID id = db.insert(
				"insert into prescriptions (encounter_id, patient_id) values (:encounter, :patient) returning id",
				params("encounter", encounterId, "patient", encounter.patientId()));
		for (var item : items) {
			db.update("""
					insert into prescription_items (prescription_id, medicine_id, medicine_name, dosage, frequency,
						duration_days, quantity)
					values (:prescription, :medicine, :name, :dosage, :frequency, :days, :quantity)""",
					params("prescription", id, "medicine", item.medicineId(), "name", item.medicineName().strip(),
							"dosage", item.dosage(), "frequency", item.frequency(), "days", item.durationDays(),
							"quantity", item.quantity()));
		}
		audit.record("PRESCRIBE", "ENCOUNTER", encounterId);
		return id;
	}

	EncounterRef requireOpen(UUID encounterId) {
		EncounterRef encounter = requireEncounter(encounterId);
		if (!"OPEN".equals(encounter.status())) {
			throw new BusinessRuleException("The encounter is closed.");
		}
		return encounter;
	}

	/** Clinical decisions belong to the doctor who owns the encounter. */
	EncounterRef requireOwnOpen(UUID encounterId) {
		EncounterRef encounter = requireOpen(encounterId);
		if (!encounter.doctorId().equals(ownDoctorProfile().id())) {
			throw new AccessDeniedException("Not your encounter");
		}
		return encounter;
	}

	private DoctorSummary ownDoctorProfile() {
		return doctors.findByUser(CurrentUser.requireId())
				.orElseThrow(() -> new BusinessRuleException("Your account has no doctor profile yet."));
	}

	@Override
	@Transactional(readOnly = true)
	public EncounterRef requireEncounter(UUID encounterId) {
		return db.require(EncounterRef.class, "select id, patient_id, doctor_id, status from encounters where id = :id",
				params("id", encounterId), "Encounter");
	}

	@Override
	@Transactional(readOnly = true)
	public UUID patientOfPrescription(UUID prescriptionId) {
		return db.require(UUID.class, "select patient_id from prescriptions where id = :id",
				params("id", prescriptionId), "Prescription");
	}

	@Override
	@Transactional(readOnly = true)
	public List<PrescriptionLine> linesOf(UUID prescriptionId) {
		return db.list(PrescriptionLine.class,
				"select * from prescription_items where prescription_id = :id order by medicine_name",
				params("id", prescriptionId));
	}

	@Override
	public void markDispensed(UUID prescriptionId) {
		if (db.update("update prescriptions set status = 'DISPENSED' where id = :id and status = 'ACTIVE'",
				params("id", prescriptionId)) == 0) {
			throw new BusinessRuleException("This prescription is not waiting to be dispensed.");
		}
	}

	@Override
	@Transactional(readOnly = true)
	public String historyOf(UUID patientId) {
		var byId = params("id", patientId);
		StringBuilder text = new StringBuilder();
		append(text, "Allergies", db.list(String.class,
				"select substance || ' (' || severity || ')' from allergies where patient_id = :id", byId));
		append(text, "Visits", db.list(String.class, """
				select to_char(opened_at, 'YYYY-MM-DD') || ': ' || coalesce(chief_complaint, 'no complaint recorded')
				from encounters where patient_id = :id order by opened_at desc limit 10""", byId));
		append(text, "Diagnoses", db.list(String.class, """
				select d.description from diagnoses d join encounters e on e.id = d.encounter_id
				where e.patient_id = :id order by e.opened_at desc limit 20""", byId));
		append(text, "Medicines", db.list(String.class, """
				select i.medicine_name || ' ' || i.dosage || ', ' || i.frequency || ' (' || r.status || ')'
				from prescription_items i join prescriptions r on r.id = i.prescription_id
				where r.patient_id = :id order by r.created_at desc limit 20""", byId));
		append(text, "Latest vitals", db.list(String.class, """
				select concat_ws(', ', 'temp ' || v.temperature_c, 'pulse ' || v.pulse,
					'BP ' || v.systolic || '/' || v.diastolic, 'SpO2 ' || v.spo2)
				from vitals v join encounters e on e.id = v.encounter_id
				where e.patient_id = :id order by v.recorded_at desc limit 1""", byId));
		append(text, "Verified lab results", db.list(String.class, """
				select t.name || ': ' || coalesce(o.result_value::text, o.result_text, '')
					|| coalesce(' ' || t.unit, '') || coalesce(' [' || o.flag || ']', '')
				from lab_orders o join lab_tests t on t.id = o.test_id
				where o.patient_id = :id and o.status = 'VERIFIED' order by o.ordered_at desc limit 15""", byId));
		return text.toString();
	}

	private static void append(StringBuilder text, String heading, List<String> lines) {
		text.append(heading).append(":\n");
		if (lines.isEmpty()) {
			text.append("- none recorded\n");
		}
		lines.forEach(line -> text.append("- ").append(line).append('\n'));
	}
}
