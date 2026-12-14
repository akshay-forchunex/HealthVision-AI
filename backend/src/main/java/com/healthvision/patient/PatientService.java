package com.healthvision.patient;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.error.ConflictException;
import com.healthvision.shared.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class PatientService implements PatientDirectory {

	private static final String SUMMARY = """
			select id, mrn, first_name || ' ' || last_name as full_name, date_of_birth, gender, monitoring_consent
			from patients where id = :id""";

	private final Db db;
	private final AuditLog audit;

	PatientService(Db db, AuditLog audit) {
		this.db = db;
		this.audit = audit;
	}

	@Override
	@Transactional(readOnly = true)
	public PatientSummary require(UUID patientId) {
		return db.require(PatientSummary.class, SUMMARY, params("id", patientId), "Patient");
	}

	@Override
	@Transactional(readOnly = true)
	public List<String> allergySubstances(UUID patientId) {
		return db.list(String.class, "select substance from allergies where patient_id = :id", params("id", patientId));
	}

	@Override
	@Transactional(readOnly = true)
	public void requireAccess(UUID patientId) {
		boolean staff = List.of("ADMIN", "DOCTOR", "NURSE", "RECEPTIONIST", "LAB_TECHNICIAN", "PHARMACIST", "BILLING_STAFF")
				.stream().anyMatch(CurrentUser::hasRole);
		boolean self = db.find(UUID.class, "select id from patients where id = :id and user_id = :user",
				params("id", patientId, "user", CurrentUser.id().orElse(null))).isPresent();
		if (!staff && !self) {
			throw new AccessDeniedException("Not your record");
		}
	}

	UUID create(PatientController.PatientRequest r) {
		if (!r.allowDuplicate() && db.find(UUID.class, """
				select id from patients where lower(first_name) = lower(:first) and lower(last_name) = lower(:last)
				and date_of_birth = :dob limit 1""",
				params("first", r.firstName().strip(), "last", r.lastName().strip(), "dob", r.dateOfBirth())).isPresent()) {
			throw new ConflictException("A patient with the same name and date of birth exists. "
					+ "Check the list, or tick 'register anyway'.");
		}
		UUID id = db.insert("""
				insert into patients (first_name, last_name, date_of_birth, gender, phone, email, address, blood_group,
					emergency_contact_name, emergency_contact_phone, insurance_provider, insurance_policy_number,
					monitoring_consent, user_id)
				values (:first, :last, :dob, :gender, :phone, :email, :address, :blood, :ecName, :ecPhone, :insurer,
					:policy, :consent, :userId) returning id""", values(r));
		audit.record("CREATE", "PATIENT", id);
		return id;
	}

	void update(UUID id, PatientController.PatientRequest r) {
		require(id);
		var values = values(r);
		values.put("id", id);
		db.update("""
				update patients set first_name = :first, last_name = :last, date_of_birth = :dob, gender = :gender,
					phone = :phone, email = :email, address = :address, blood_group = :blood,
					emergency_contact_name = :ecName, emergency_contact_phone = :ecPhone, insurance_provider = :insurer,
					insurance_policy_number = :policy, monitoring_consent = :consent, user_id = :userId
				where id = :id""", values);
		audit.record("UPDATE", "PATIENT", id);
	}

	private static java.util.Map<String, Object> values(PatientController.PatientRequest r) {
		return params("first", r.firstName().strip(), "last", r.lastName().strip(), "dob", r.dateOfBirth(),
				"gender", r.gender(), "phone", r.phone(), "email", r.email(), "address", r.address(),
				"blood", r.bloodGroup(), "ecName", r.emergencyContactName(), "ecPhone", r.emergencyContactPhone(),
				"insurer", r.insuranceProvider(), "policy", r.insurancePolicyNumber(),
				"consent", r.monitoringConsent(), "userId", r.userId());
	}
}
