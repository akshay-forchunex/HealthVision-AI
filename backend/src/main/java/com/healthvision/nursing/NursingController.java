package com.healthvision.nursing;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.error.BusinessRuleException;
import com.healthvision.shared.security.CurrentUser;
import com.healthvision.ward.AdmissionDirectory;
import com.healthvision.ward.AdmissionRef;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/nursing")
@PreAuthorize("hasAnyRole('NURSE','DOCTOR')")
class NursingController {

	private final Db db;
	private final AdmissionDirectory admissions;
	private final AuditLog audit;

	NursingController(Db db, AdmissionDirectory admissions, AuditLog audit) {
		this.db = db;
		this.admissions = admissions;
		this.audit = audit;
	}

	record TaskRequest(@NotBlank @Size(max = 200) String title, @NotNull OffsetDateTime dueAt) {
	}

	record Task(UUID id, String title, OffsetDateTime dueAt, OffsetDateTime doneAt, String doneBy) {
	}

	record AdministrationRequest(@NotNull UUID prescriptionItemId, @Size(max = 300) String note) {
	}

	record Administration(UUID id, String medicineName, String dosage, String givenBy, OffsetDateTime givenAt,
			String note) {
	}

	record Medication(UUID id, String medicineName, String dosage, String frequency) {
	}

	record NoteRequest(@NotBlank @Size(max = 2000) String text) {
	}

	record Note(UUID id, String author, String text, OffsetDateTime createdAt) {
	}

	record Chart(AdmissionRef admission, List<Task> tasks, List<Medication> medications,
			List<Administration> administrations, List<Note> notes) {
	}

	@GetMapping("/admissions/{id}/chart")
	Chart chart(@PathVariable UUID id) {
		AdmissionRef admission = admissions.require(id);
		audit.record("VIEW", "ADMISSION", id);
		var byId = params("id", id);
		return new Chart(admission,
				db.list(Task.class, """
						select t.id, t.title, t.due_at, t.done_at, u.full_name as done_by from nursing_tasks t
						left join users u on u.id = t.done_by where t.admission_id = :id order by t.due_at""", byId),
				db.list(Medication.class, """
						select i.id, i.medicine_name, i.dosage, i.frequency from prescription_items i
						join prescriptions r on r.id = i.prescription_id
						where r.patient_id = :patient and r.status <> 'CANCELLED' order by r.created_at desc""",
						params("patient", admission.patientId())),
				db.list(Administration.class, """
						select m.id, i.medicine_name, i.dosage, u.full_name as given_by, m.given_at, m.note
						from medication_administrations m join prescription_items i on i.id = m.prescription_item_id
						join users u on u.id = m.given_by where m.admission_id = :id order by m.given_at desc""", byId),
				db.list(Note.class, """
						select n.id, u.full_name as author, n.text, n.created_at from nursing_notes n
						join users u on u.id = n.author_id where n.admission_id = :id order by n.created_at desc""", byId));
	}

	@PostMapping("/admissions/{id}/tasks")
	@ResponseStatus(HttpStatus.CREATED)
	void addTask(@PathVariable UUID id, @Valid @RequestBody TaskRequest request) {
		admissions.requireActive(id);
		db.update("insert into nursing_tasks (admission_id, title, due_at) values (:id, :title, :due)",
				params("id", id, "title", request.title().strip(), "due", request.dueAt()));
	}

	@PostMapping("/tasks/{taskId}/complete")
	@PreAuthorize("hasRole('NURSE')")
	void complete(@PathVariable UUID taskId) {
		if (db.update("update nursing_tasks set done_at = now(), done_by = :user where id = :id and done_at is null",
				params("id", taskId, "user", CurrentUser.requireId())) == 0) {
			throw new BusinessRuleException("The task is already done or does not exist.");
		}
	}

	@PostMapping("/admissions/{id}/medications")
	@PreAuthorize("hasRole('NURSE')")
	@ResponseStatus(HttpStatus.CREATED)
	void administer(@PathVariable UUID id, @Valid @RequestBody AdministrationRequest request) {
		AdmissionRef admission = admissions.requireActive(id);
		if (db.find(UUID.class, """
				select i.id from prescription_items i join prescriptions r on r.id = i.prescription_id
				where i.id = :item and r.patient_id = :patient and r.status <> 'CANCELLED'""",
				params("item", request.prescriptionItemId(), "patient", admission.patientId())).isEmpty()) {
			throw new BusinessRuleException("That medicine is not prescribed for this patient.");
		}
		db.update("""
				insert into medication_administrations (admission_id, prescription_item_id, given_by, note)
				values (:id, :item, :user, :note)""",
				params("id", id, "item", request.prescriptionItemId(), "user", CurrentUser.requireId(),
						"note", request.note()));
		audit.record("ADMINISTER", "ADMISSION", id);
	}

	@PostMapping("/admissions/{id}/notes")
	@ResponseStatus(HttpStatus.CREATED)
	void addNote(@PathVariable UUID id, @Valid @RequestBody NoteRequest request) {
		admissions.requireActive(id);
		db.update("insert into nursing_notes (admission_id, author_id, text) values (:id, :user, :text)",
				params("id", id, "user", CurrentUser.requireId(), "text", request.text()));
	}
}
