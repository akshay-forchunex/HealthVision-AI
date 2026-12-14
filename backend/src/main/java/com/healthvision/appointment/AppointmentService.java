package com.healthvision.appointment;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.doctor.DoctorDirectory;
import com.healthvision.doctor.Slot;
import com.healthvision.patient.PatientDirectory;
import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.error.BusinessRuleException;
import com.healthvision.shared.error.ConflictException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class AppointmentService implements AppointmentWorkflow {

	private final Db db;
	private final DoctorDirectory doctors;
	private final PatientDirectory patients;
	private final AuditLog audit;

	AppointmentService(Db db, DoctorDirectory doctors, PatientDirectory patients, AuditLog audit) {
		this.db = db;
		this.doctors = doctors;
		this.patients = patients;
		this.audit = audit;
	}

	record Busy(OffsetDateTime startsAt, OffsetDateTime endsAt) {
	}

	@Transactional(readOnly = true)
	List<Slot> freeSlots(UUID doctorId, LocalDate date) {
		var zone = ZoneId.systemDefault();
		List<Busy> busy = db.list(Busy.class, """
				select starts_at, ends_at from appointments where doctor_id = :id
				and status not in ('CANCELLED', 'NO_SHOW') and starts_at < :to and ends_at > :from""",
				params("id", doctorId, "from", date.atStartOfDay(zone).toOffsetDateTime(),
						"to", date.plusDays(1).atStartOfDay(zone).toOffsetDateTime()));
		OffsetDateTime now = OffsetDateTime.now();
		return doctors.scheduledSlots(doctorId, date).stream()
				.filter(slot -> slot.startsAt().isAfter(now))
				.filter(slot -> busy.stream().noneMatch(b -> b.startsAt().isBefore(slot.endsAt())
						&& b.endsAt().isAfter(slot.startsAt())))
				.toList();
	}

	UUID book(UUID patientId, UUID doctorId, OffsetDateTime startsAt, String reason) {
		patients.require(patientId);
		Slot slot = requireFreeSlot(doctorId, startsAt);
		try {
			UUID id = db.insert("""
					insert into appointments (patient_id, doctor_id, starts_at, ends_at, reason)
					values (:patient, :doctor, :start, :end, :reason) returning id""",
					params("patient", patientId, "doctor", doctorId, "start", slot.startsAt(), "end", slot.endsAt(),
							"reason", reason));
			audit.record("BOOK", "APPOINTMENT", id);
			return id;
		}
		catch (DataIntegrityViolationException ex) {
			throw new ConflictException("The doctor or the patient already has an appointment at that time.");
		}
	}

	void reschedule(UUID id, OffsetDateTime startsAt) {
		AppointmentRef appointment = require(id);
		if (!"BOOKED".equals(appointment.status())) {
			throw new BusinessRuleException("Only booked appointments can be rescheduled.");
		}
		Slot slot = requireFreeSlot(appointment.doctorId(), startsAt);
		try {
			db.update("update appointments set starts_at = :start, ends_at = :end where id = :id",
					params("id", id, "start", slot.startsAt(), "end", slot.endsAt()));
		}
		catch (DataIntegrityViolationException ex) {
			throw new ConflictException("That time is no longer free.");
		}
		audit.record("RESCHEDULE", "APPOINTMENT", id);
	}

	/** Moves to a new status only from one of the allowed ones, atomically. */
	void transition(UUID id, String to, String... from) {
		require(id);
		int changed = db.update("update appointments set status = :to where id = :id and status in (:from)",
				params("id", id, "to", to, "from", List.of(from)));
		if (changed == 0) {
			throw new BusinessRuleException("The appointment cannot move to " + to + " from its current status.");
		}
		audit.record(to, "APPOINTMENT", id);
	}

	@Override
	public AppointmentRef startConsultation(UUID appointmentId) {
		transition(appointmentId, "IN_CONSULTATION", "CHECKED_IN");
		return require(appointmentId);
	}

	@Override
	public void completeConsultation(UUID appointmentId) {
		transition(appointmentId, "COMPLETED", "IN_CONSULTATION");
	}

	private AppointmentRef require(UUID id) {
		return db.require(AppointmentRef.class, "select id, patient_id, doctor_id, status from appointments where id = :id",
				params("id", id), "Appointment");
	}

	private Slot requireFreeSlot(UUID doctorId, OffsetDateTime startsAt) {
		LocalDate date = startsAt.atZoneSameInstant(ZoneId.systemDefault()).toLocalDate();
		return freeSlots(doctorId, date).stream().filter(slot -> slot.startsAt().isEqual(startsAt)).findFirst()
				.orElseThrow(() -> new BusinessRuleException("That is not a free slot for this doctor."));
	}
}
