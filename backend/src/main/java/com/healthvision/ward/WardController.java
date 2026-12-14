package com.healthvision.ward;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.billing.ChargeRecorder;
import com.healthvision.doctor.DoctorDirectory;
import com.healthvision.patient.PatientDirectory;
import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.error.BusinessRuleException;
import com.healthvision.shared.error.ConflictException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class WardController implements AdmissionDirectory {

	private static final String ADMITTERS = "hasAnyRole('ADMIN','DOCTOR','RECEPTIONIST')";

	private final Db db;
	private final PatientDirectory patients;
	private final DoctorDirectory doctors;
	private final ChargeRecorder billing;
	private final AuditLog audit;

	WardController(Db db, PatientDirectory patients, DoctorDirectory doctors, ChargeRecorder billing, AuditLog audit) {
		this.db = db;
		this.patients = patients;
		this.doctors = doctors;
		this.billing = billing;
		this.audit = audit;
	}

	record WardRequest(@NotBlank @Size(max = 100) String name, @NotNull @DecimalMin("0") BigDecimal dailyRate) {
	}

	record Ward(UUID id, String name, BigDecimal dailyRate) {
	}

	record BedRequest(@NotNull UUID wardId, @NotBlank @Size(max = 20) String bedNumber) {
	}

	record Bed(UUID id, String ward, String bedNumber, String status, String patientName) {
	}

	record AdmitRequest(@NotNull UUID patientId, @NotNull UUID doctorId, @NotNull UUID bedId,
			@NotBlank @Size(max = 500) String reason) {
	}

	record TransferRequest(@NotNull UUID bedId) {
	}

	record DischargeRequest(@NotBlank @Size(max = 5000) String summary) {
	}

	record Admission(UUID id, UUID patientId, String patientName, String mrn, String doctorName, String bedLabel,
			String status, String reason, OffsetDateTime admittedAt, OffsetDateTime dischargedAt, String dischargeSummary) {
	}

	record Stay(UUID patientId, OffsetDateTime admittedAt, BigDecimal dailyRate, String ward) {
	}

	@GetMapping("/wards")
	List<Ward> wards() {
		return db.list(Ward.class, "select * from wards order by name", params());
	}

	@PostMapping("/wards")
	@PreAuthorize("hasRole('ADMIN')")
	@ResponseStatus(HttpStatus.CREATED)
	void addWard(@Valid @RequestBody WardRequest r) {
		db.update("insert into wards (name, daily_rate) values (:name, :rate)",
				params("name", r.name().strip(), "rate", r.dailyRate()));
	}

	@GetMapping("/beds")
	@PreAuthorize("hasAnyRole('ADMIN','DOCTOR','NURSE','RECEPTIONIST')")
	List<Bed> beds() {
		return db.list(Bed.class, """
				select b.id, w.name as ward, b.bed_number, b.status,
					p.first_name || ' ' || p.last_name as patient_name
				from beds b join wards w on w.id = b.ward_id
				left join admissions a on a.bed_id = b.id and a.status = 'ADMITTED'
				left join patients p on p.id = a.patient_id order by w.name, b.bed_number""", params());
	}

	@PostMapping("/beds")
	@PreAuthorize("hasRole('ADMIN')")
	@ResponseStatus(HttpStatus.CREATED)
	void addBed(@Valid @RequestBody BedRequest r) {
		db.update("insert into beds (ward_id, bed_number) values (:ward, :number)",
				params("ward", r.wardId(), "number", r.bedNumber().strip()));
	}

	@PostMapping("/beds/{id}/ready")
	@PreAuthorize("hasAnyRole('ADMIN','NURSE')")
	void ready(@PathVariable UUID id) {
		if (db.update("update beds set status = 'AVAILABLE' where id = :id and status in ('CLEANING', 'MAINTENANCE')",
				params("id", id)) == 0) {
			throw new BusinessRuleException("Only a bed being cleaned or maintained can be marked ready.");
		}
	}

	@GetMapping("/admissions")
	@PreAuthorize("hasAnyRole('ADMIN','DOCTOR','NURSE','RECEPTIONIST')")
	List<Admission> admissions() {
		return db.list(Admission.class, """
				select a.id, a.patient_id, p.first_name || ' ' || p.last_name as patient_name, p.mrn,
					u.full_name as doctor_name, w.name || ' / ' || b.bed_number as bed_label, a.status, a.reason,
					a.admitted_at, a.discharged_at, a.discharge_summary
				from admissions a join patients p on p.id = a.patient_id join doctors d on d.id = a.doctor_id
				join users u on u.id = d.user_id join beds b on b.id = a.bed_id join wards w on w.id = b.ward_id
				order by (a.status = 'DISCHARGED'), a.admitted_at desc limit 200""", params());
	}

	@PostMapping("/admissions")
	@PreAuthorize(ADMITTERS)
	@ResponseStatus(HttpStatus.CREATED)
	@Transactional
	public void admit(@Valid @RequestBody AdmitRequest r) {
		patients.require(r.patientId());
		doctors.require(r.doctorId());
		if (db.find(UUID.class, "select id from admissions where patient_id = :id and status = 'ADMITTED'",
				params("id", r.patientId())).isPresent()) {
			throw new ConflictException("The patient is already admitted.");
		}
		occupy(r.bedId());
		UUID id = db.insert("""
				insert into admissions (patient_id, doctor_id, bed_id, reason)
				values (:patient, :doctor, :bed, :reason) returning id""",
				params("patient", r.patientId(), "doctor", r.doctorId(), "bed", r.bedId(), "reason", r.reason()));
		audit.record("ADMIT", "ADMISSION", id);
	}

	@PostMapping("/admissions/{id}/transfer")
	@PreAuthorize(ADMITTERS)
	@Transactional
	public void transfer(@PathVariable UUID id, @Valid @RequestBody TransferRequest request) {
		requireActive(id);
		occupy(request.bedId());
		db.update("update beds set status = 'CLEANING' where id = (select bed_id from admissions where id = :id)",
				params("id", id));
		db.update("update admissions set bed_id = :bed where id = :id", params("id", id, "bed", request.bedId()));
		audit.record("TRANSFER", "ADMISSION", id);
	}

	@PostMapping("/admissions/{id}/discharge")
	@PreAuthorize("hasRole('DOCTOR')")
	@Transactional
	public void discharge(@PathVariable UUID id, @Valid @RequestBody DischargeRequest request) {
		requireActive(id);
		Stay stay = db.require(Stay.class, """
				select a.patient_id, a.admitted_at, w.daily_rate, w.name as ward from admissions a
				join beds b on b.id = a.bed_id join wards w on w.id = b.ward_id where a.id = :id""",
				params("id", id), "Admission");
		db.update("update beds set status = 'CLEANING' where id = (select bed_id from admissions where id = :id)",
				params("id", id));
		db.update("""
				update admissions set status = 'DISCHARGED', discharged_at = now(), discharge_summary = :summary
				where id = :id""", params("id", id, "summary", request.summary()));
		// Every started day is billed, at the rate of the ward the patient left from.
		long days = Math.max(1, Duration.between(stay.admittedAt(), OffsetDateTime.now()).plusHours(23).toDays());
		billing.charge(stay.patientId(), "BED", id, stay.ward() + " bed, " + days + " day(s)",
				stay.dailyRate().multiply(BigDecimal.valueOf(days)));
		audit.record("DISCHARGE", "ADMISSION", id);
	}

	private void occupy(UUID bedId) {
		if (db.update("update beds set status = 'OCCUPIED' where id = :id and status = 'AVAILABLE'",
				params("id", bedId)) == 0) {
			throw new ConflictException("That bed is not available.");
		}
	}

	@Override
	public AdmissionRef require(UUID admissionId) {
		return db.require(AdmissionRef.class, """
				select a.id, a.patient_id, a.status, w.name || ' / ' || b.bed_number as bed_label from admissions a
				join beds b on b.id = a.bed_id join wards w on w.id = b.ward_id where a.id = :id""",
				params("id", admissionId), "Admission");
	}

	@Override
	public AdmissionRef requireActive(UUID admissionId) {
		AdmissionRef admission = require(admissionId);
		if (!"ADMITTED".equals(admission.status())) {
			throw new BusinessRuleException("The patient has been discharged.");
		}
		return admission;
	}
}
