package com.healthvision.patient;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.security.CurrentUser;
import com.healthvision.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/patients")
class PatientController {

	private static final String STAFF = "hasAnyRole('ADMIN','DOCTOR','NURSE','RECEPTIONIST','LAB_TECHNICIAN','PHARMACIST','BILLING_STAFF')";
	private static final String REGISTRARS = "hasAnyRole('ADMIN','RECEPTIONIST')";
	private static final String PHONE = "^[+0-9 ()-]{7,20}$";

	private final PatientService patients;
	private final Db db;
	private final AuditLog audit;

	PatientController(PatientService patients, Db db, AuditLog audit) {
		this.patients = patients;
		this.db = db;
		this.audit = audit;
	}

	record PatientRequest(@NotBlank @Size(max = 80) String firstName, @NotBlank @Size(max = 80) String lastName,
			@NotNull @PastOrPresent LocalDate dateOfBirth, @NotNull @Pattern(regexp = "MALE|FEMALE|OTHER") String gender,
			@NotNull @Pattern(regexp = PHONE, message = "is not a valid phone number") String phone,
			@Email @Size(max = 254) String email, @Size(max = 300) String address, @Size(max = 5) String bloodGroup,
			@Size(max = 150) String emergencyContactName,
			@Pattern(regexp = PHONE, message = "is not a valid phone number") String emergencyContactPhone,
			@Size(max = 100) String insuranceProvider, @Size(max = 60) String insurancePolicyNumber,
			boolean monitoringConsent, UUID userId, boolean allowDuplicate) {
	}

	record Patient(UUID id, String mrn, String firstName, String lastName, LocalDate dateOfBirth, String gender,
			String phone, String email, String address, String bloodGroup, String emergencyContactName,
			String emergencyContactPhone, String insuranceProvider, String insurancePolicyNumber,
			boolean monitoringConsent, UUID userId) {
	}

	record AllergyRequest(@NotBlank @Size(max = 100) String substance,
			@NotNull @Pattern(regexp = "MILD|MODERATE|SEVERE") String severity, @Size(max = 200) String reaction) {
	}

	record Allergy(UUID id, String substance, String severity, String reaction) {
	}

	@GetMapping
	@PreAuthorize(STAFF)
	PageResponse<Patient> list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return db.page(Patient.class, """
				select * from patients
				where :q = '' or lower(first_name || ' ' || last_name) like :like or lower(mrn) like :like or phone like :like
				order by last_name, first_name, id""",
				params("q", q.strip(), "like", "%" + q.strip().toLowerCase() + "%"), page, size);
	}

	/** The record linked to the signed-in patient account. */
	@GetMapping("/me")
	@PreAuthorize("hasRole('PATIENT')")
	Patient me() {
		return db.require(Patient.class, "select * from patients where user_id = :user",
				params("user", CurrentUser.requireId()), "Patient record");
	}

	@GetMapping("/{id}")
	Patient get(@PathVariable UUID id) {
		patients.requireAccess(id);
		Patient patient = db.require(Patient.class, "select * from patients where id = :id", params("id", id), "Patient");
		audit.record("VIEW", "PATIENT", id);
		return patient;
	}

	@PostMapping
	@PreAuthorize(REGISTRARS)
	@ResponseStatus(HttpStatus.CREATED)
	Patient create(@Valid @RequestBody PatientRequest request) {
		UUID id = patients.create(request);
		return db.require(Patient.class, "select * from patients where id = :id", params("id", id), "Patient");
	}

	@PutMapping("/{id}")
	@PreAuthorize(REGISTRARS)
	Patient update(@PathVariable UUID id, @Valid @RequestBody PatientRequest request) {
		patients.update(id, request);
		return db.require(Patient.class, "select * from patients where id = :id", params("id", id), "Patient");
	}

	@GetMapping("/{id}/allergies")
	List<Allergy> allergies(@PathVariable UUID id) {
		patients.requireAccess(id);
		return db.list(Allergy.class, "select * from allergies where patient_id = :id order by substance", params("id", id));
	}

	@PostMapping("/{id}/allergies")
	@PreAuthorize("hasAnyRole('ADMIN','DOCTOR','NURSE')")
	@ResponseStatus(HttpStatus.CREATED)
	void addAllergy(@PathVariable UUID id, @Valid @RequestBody AllergyRequest request) {
		patients.require(id);
		db.update("insert into allergies (patient_id, substance, severity, reaction) values (:id, :s, :v, :r)",
				params("id", id, "s", request.substance().strip(), "v", request.severity(), "r", request.reaction()));
		audit.record("ADD_ALLERGY", "PATIENT", id);
	}
}
