package com.healthvision.doctor;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.shared.db.Db;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class DoctorService implements DoctorDirectory {

	private static final String SUMMARY = """
			select d.id, d.user_id, u.full_name, d.specialty, d.consultation_fee, d.active
			from doctors d join users u on u.id = d.user_id""";

	private final Db db;

	DoctorService(Db db) {
		this.db = db;
	}

	@Override
	public DoctorSummary require(UUID doctorId) {
		return db.require(DoctorSummary.class, SUMMARY + " where d.id = :id", params("id", doctorId), "Doctor");
	}

	@Override
	public Optional<DoctorSummary> findByUser(UUID userId) {
		return db.find(DoctorSummary.class, SUMMARY + " where d.user_id = :id", params("id", userId));
	}

	record Shift(LocalTime startTime, LocalTime endTime, int slotMinutes) {
	}

	@Override
	public List<Slot> scheduledSlots(UUID doctorId, LocalDate date) {
		if (!require(doctorId).active() || db.find(UUID.class,
				"select id from doctor_leaves where doctor_id = :id and leave_date = :date",
				params("id", doctorId, "date", date)).isPresent()) {
			return List.of();
		}
		List<Slot> slots = new ArrayList<>();
		for (Shift shift : db.list(Shift.class, """
				select start_time, end_time, slot_minutes from doctor_schedules
				where doctor_id = :id and day_of_week = :day order by start_time""",
				params("id", doctorId, "day", date.getDayOfWeek().getValue()))) {
			var start = date.atTime(shift.startTime());
			var end = date.atTime(shift.endTime());
			while (!start.plusMinutes(shift.slotMinutes()).isAfter(end)) {
				var next = start.plusMinutes(shift.slotMinutes());
				ZoneId zone = ZoneId.systemDefault();
				slots.add(new Slot(start.atZone(zone).toOffsetDateTime(), next.atZone(zone).toOffsetDateTime()));
				start = next;
			}
		}
		return slots;
	}
}
