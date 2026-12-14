package com.healthvision.appointment;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.doctor.Slot;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.security.CurrentUser;
import com.healthvision.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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
class AppointmentController {

	private static final String DESK = "hasAnyRole('ADMIN','RECEPTIONIST')";

	private final AppointmentService appointments;
	private final Db db;

	AppointmentController(AppointmentService appointments, Db db) {
		this.appointments = appointments;
		this.db = db;
	}

	record BookingRequest(@NotNull UUID patientId, @NotNull UUID doctorId, @NotNull OffsetDateTime startsAt,
			@Size(max = 300) String reason) {
	}

	record RescheduleRequest(@NotNull OffsetDateTime startsAt) {
	}

	record Appointment(UUID id, UUID patientId, String patientName, UUID doctorId, String doctorName,
			OffsetDateTime startsAt, OffsetDateTime endsAt, String status, String reason) {
	}

	/** Doctors see their own list and patients their own bookings; other staff see all. */
	@GetMapping("/appointments")
	@PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','NURSE','DOCTOR','PATIENT')")
	PageResponse<Appointment> list(@RequestParam(required = false) LocalDate date,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		var zone = ZoneId.systemDefault();
		boolean seesAll = CurrentUser.hasRole("ADMIN") || CurrentUser.hasRole("RECEPTIONIST") || CurrentUser.hasRole("NURSE");
		String sql = """
				select a.id, a.patient_id, p.first_name || ' ' || p.last_name as patient_name, a.doctor_id,
					u.full_name as doctor_name, a.starts_at, a.ends_at, a.status, a.reason
				from appointments a join patients p on p.id = a.patient_id
				join doctors d on d.id = a.doctor_id join users u on u.id = d.user_id
				where (:seesAll or d.user_id = :user or p.user_id = :user)""";
		var values = params("seesAll", seesAll, "user", CurrentUser.requireId());
		if (date != null) {
			sql += " and a.starts_at >= :from and a.starts_at < :to";
			values.put("from", date.atStartOfDay(zone).toOffsetDateTime());
			values.put("to", date.plusDays(1).atStartOfDay(zone).toOffsetDateTime());
		}
		return db.page(Appointment.class, sql + " order by a.starts_at, a.id", values, page, size);
	}

	@GetMapping("/doctors/{id}/slots")
	List<Slot> slots(@PathVariable UUID id, @RequestParam LocalDate date) {
		return appointments.freeSlots(id, date);
	}

	@PostMapping("/appointments")
	@PreAuthorize(DESK)
	@ResponseStatus(HttpStatus.CREATED)
	void book(@Valid @RequestBody BookingRequest r) {
		appointments.book(r.patientId(), r.doctorId(), r.startsAt(), r.reason());
	}

	@PostMapping("/appointments/{id}/reschedule")
	@PreAuthorize(DESK)
	void reschedule(@PathVariable UUID id, @Valid @RequestBody RescheduleRequest request) {
		appointments.reschedule(id, request.startsAt());
	}

	@PostMapping("/appointments/{id}/check-in")
	@PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','NURSE')")
	void checkIn(@PathVariable UUID id) {
		appointments.transition(id, "CHECKED_IN", "BOOKED");
	}

	@PostMapping("/appointments/{id}/cancel")
	@PreAuthorize(DESK)
	void cancel(@PathVariable UUID id) {
		appointments.transition(id, "CANCELLED", "BOOKED", "CHECKED_IN");
	}

	@PostMapping("/appointments/{id}/no-show")
	@PreAuthorize(DESK)
	void noShow(@PathVariable UUID id) {
		appointments.transition(id, "NO_SHOW", "BOOKED");
	}
}
