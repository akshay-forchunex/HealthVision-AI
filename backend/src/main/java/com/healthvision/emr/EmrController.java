package com.healthvision.emr;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.patient.PatientDirectory;
import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.error.BusinessRuleException;
import com.healthvision.shared.error.ResourceNotFoundException;
import com.healthvision.shared.security.CurrentUser;
import com.healthvision.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class EmrController {

	private static final String CLINICIANS = "hasAnyRole('DOCTOR','NURSE')";
	private static final String DOCTOR = "hasRole('DOCTOR')";

	private final EmrService emr;
	private final ClinicalNoteRepository notes;
	private final PatientDirectory patients;
	private final Db db;
	private final AuditLog audit;

	EmrController(EmrService emr, ClinicalNoteRepository notes, PatientDirectory patients, Db db, AuditLog audit) {
		this.emr = emr;
		this.notes = notes;
		this.patients = patients;
		this.db = db;
		this.audit = audit;
	}

	record StartRequest(UUID appointmentId, UUID patientId, @Size(max = 500) String chiefComplaint) {
	}

	record VitalsRequest(@DecimalMin("25") @DecimalMax("45") BigDecimal temperatureC, @Min(20) @Max(250) Integer pulse,
			@Min(40) @Max(300) Integer systolic, @Min(20) @Max(200) Integer diastolic, @Min(30) @Max(100) Integer spo2,
			@DecimalMin("0.3") @DecimalMax("500") BigDecimal weightKg) {
	}

	record DiagnosisRequest(@Size(max = 10) String icdCode, @NotBlank @Size(max = 300) String description) {
	}

	record TextRequest(@NotBlank @Size(max = 10000) String text) {
	}

	record PrescriptionItemRequest(UUID medicineId, @NotBlank @Size(max = 150) String medicineName,
			@NotBlank @Size(max = 80) String dosage, @NotBlank @Size(max = 80) String frequency,
			@Min(1) @Max(365) int durationDays, @Min(1) @Max(1000) int quantity) {
	}

	record PrescriptionRequest(@NotEmpty List<@Valid PrescriptionItemRequest> items, boolean overrideAllergy) {
	}

	record Encounter(UUID id, UUID patientId, String patientName, String mrn, String doctorName, String status,
			String chiefComplaint, OffsetDateTime openedAt, OffsetDateTime closedAt) {
	}

	record Vitals(UUID id, BigDecimal temperatureC, Integer pulse, Integer systolic, Integer diastolic, Integer spo2,
			BigDecimal weightKg, OffsetDateTime recordedAt) {
	}

	record Diagnosis(UUID id, String icdCode, String description) {
	}

	record Prescription(UUID id, String status, OffsetDateTime createdAt, List<PrescriptionLine> items) {
	}

	record PrescriptionHeader(UUID id, String status, OffsetDateTime createdAt) {
	}

	record Note(String id, String author, boolean mine, String text, Instant createdAt, Instant signedAt,
			List<ClinicalNote.Addendum> addenda) {
	}

	record Detail(Encounter encounter, List<Vitals> vitals, List<Diagnosis> diagnoses, List<Prescription> prescriptions,
			List<Note> notes) {
	}

	record Created(UUID id) {
	}

	private static final String ENCOUNTERS = """
			select e.id, e.patient_id, p.first_name || ' ' || p.last_name as patient_name, p.mrn,
				u.full_name as doctor_name, e.status, e.chief_complaint, e.opened_at, e.closed_at
			from encounters e join patients p on p.id = e.patient_id
			join doctors d on d.id = e.doctor_id join users u on u.id = d.user_id""";

	/** Clinicians see every encounter; a patient sees their own. */
	@GetMapping("/encounters")
	@PreAuthorize("hasAnyRole('DOCTOR','NURSE','PATIENT')")
	PageResponse<Encounter> list(@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		boolean clinician = CurrentUser.hasRole("DOCTOR") || CurrentUser.hasRole("NURSE");
		return db.page(Encounter.class,
				ENCOUNTERS + " where (:all or p.user_id = :user) order by e.opened_at desc, e.id",
				params("all", clinician, "user", CurrentUser.requireId()), page, size);
	}

	/** Every read is audited. */
	@GetMapping("/encounters/{id}")
	@PreAuthorize("hasAnyRole('DOCTOR','NURSE','PATIENT')")
	Detail detail(@PathVariable UUID id) {
		Encounter encounter = db.require(Encounter.class, ENCOUNTERS + " where e.id = :id", params("id", id), "Encounter");
		boolean clinician = CurrentUser.hasRole("DOCTOR") || CurrentUser.hasRole("NURSE");
		if (!clinician) {
			patients.requireAccess(encounter.patientId());
		}
		audit.record("VIEW", "ENCOUNTER", id);
		var byId = params("id", id);
		List<Prescription> prescriptions = db.list(PrescriptionHeader.class,
				"select id, status, created_at from prescriptions where encounter_id = :id order by created_at", byId)
				.stream().map(p -> new Prescription(p.id(), p.status(), p.createdAt(), emr.linesOf(p.id()))).toList();
		UUID me = CurrentUser.requireId();
		// Patients see signed notes only.
		List<Note> visible = notes.findByEncounterIdOrderByCreatedAt(id).stream()
				.filter(n -> clinician || n.signedAt != null)
				.map(n -> new Note(n.id, n.author, me.equals(n.authorId), n.text, n.createdAt, n.signedAt, n.addenda))
				.toList();
		return new Detail(encounter,
				db.list(Vitals.class, "select * from vitals where encounter_id = :id order by recorded_at", byId),
				db.list(Diagnosis.class, "select * from diagnoses where encounter_id = :id order by description", byId),
				prescriptions, visible);
	}

	@PostMapping("/encounters")
	@PreAuthorize(CLINICIANS)
	@ResponseStatus(HttpStatus.CREATED)
	Created start(@Valid @RequestBody StartRequest request) {
		if (request.appointmentId() != null) {
			return new Created(emr.startFromAppointment(request.appointmentId(), request.chiefComplaint()));
		}
		if (request.patientId() == null || !CurrentUser.hasRole("DOCTOR")) {
			throw new BusinessRuleException("Choose an appointment, or be a doctor and choose a patient.");
		}
		return new Created(emr.startDirect(request.patientId(), request.chiefComplaint()));
	}

	@PostMapping("/encounters/{id}/vitals")
	@PreAuthorize(CLINICIANS)
	@ResponseStatus(HttpStatus.CREATED)
	void vitals(@PathVariable UUID id, @Valid @RequestBody VitalsRequest r) {
		emr.requireOpen(id);
		db.update("""
				insert into vitals (encounter_id, temperature_c, pulse, systolic, diastolic, spo2, weight_kg, recorded_by)
				values (:id, :temp, :pulse, :sys, :dia, :spo2, :weight, :user)""",
				params("id", id, "temp", r.temperatureC(), "pulse", r.pulse(), "sys", r.systolic(), "dia", r.diastolic(),
						"spo2", r.spo2(), "weight", r.weightKg(), "user", CurrentUser.requireId()));
	}

	@PostMapping("/encounters/{id}/diagnoses")
	@PreAuthorize(DOCTOR)
	@ResponseStatus(HttpStatus.CREATED)
	void diagnose(@PathVariable UUID id, @Valid @RequestBody DiagnosisRequest request) {
		emr.requireOwnOpen(id);
		db.update("insert into diagnoses (encounter_id, icd_code, description) values (:id, :code, :text)",
				params("id", id, "code", request.icdCode(), "text", request.description().strip()));
	}

	@PostMapping("/encounters/{id}/prescriptions")
	@PreAuthorize(DOCTOR)
	@ResponseStatus(HttpStatus.CREATED)
	Created prescribe(@PathVariable UUID id, @Valid @RequestBody PrescriptionRequest request) {
		return new Created(emr.prescribe(id, request.items(), request.overrideAllergy()));
	}

	@PostMapping("/encounters/{id}/close")
	@PreAuthorize(DOCTOR)
	void close(@PathVariable UUID id) {
		emr.close(id);
	}

	@PostMapping("/encounters/{id}/notes")
	@PreAuthorize(CLINICIANS)
	@ResponseStatus(HttpStatus.CREATED)
	void addNote(@PathVariable UUID id, @Valid @RequestBody TextRequest request) {
		emr.requireOpen(id);
		ClinicalNote note = new ClinicalNote();
		note.encounterId = id;
		note.authorId = CurrentUser.requireId();
		note.author = currentName();
		note.text = request.text();
		note.createdAt = Instant.now();
		notes.save(note);
		audit.record("ADD_NOTE", "ENCOUNTER", id);
	}

	@PostMapping("/notes/{noteId}/sign")
	@PreAuthorize(CLINICIANS)
	void sign(@PathVariable String noteId) {
		ClinicalNote note = requireNote(noteId);
		if (!note.authorId.equals(CurrentUser.requireId())) {
			throw new AccessDeniedException("Only the author may sign");
		}
		if (note.signedAt != null) {
			throw new BusinessRuleException("The note is already signed.");
		}
		note.signedAt = Instant.now();
		notes.save(note);
		audit.record("SIGN_NOTE", "ENCOUNTER", note.encounterId);
	}

	@PostMapping("/notes/{noteId}/addenda")
	@PreAuthorize(CLINICIANS)
	void amend(@PathVariable String noteId, @Valid @RequestBody TextRequest request) {
		ClinicalNote note = requireNote(noteId);
		if (note.signedAt == null) {
			throw new BusinessRuleException("Only signed notes take addenda.");
		}
		note.addenda.add(new ClinicalNote.Addendum(currentName(), request.text(), Instant.now()));
		notes.save(note);
		audit.record("AMEND_NOTE", "ENCOUNTER", note.encounterId);
	}

	private ClinicalNote requireNote(String id) {
		return notes.findById(id).orElseThrow(() -> new ResourceNotFoundException("Note not found"));
	}

	private String currentName() {
		return db.require(String.class, "select full_name from users where id = :id",
				params("id", CurrentUser.requireId()), "User");
	}
}
