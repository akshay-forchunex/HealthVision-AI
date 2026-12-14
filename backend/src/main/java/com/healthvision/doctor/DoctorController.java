package com.healthvision.doctor;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.identity.Role;
import com.healthvision.identity.UserDirectory;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.error.BusinessRuleException;
import com.healthvision.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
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
class DoctorController {

	private final Db db;
	private final UserDirectory users;

	DoctorController(Db db, UserDirectory users) {
		this.db = db;
		this.users = users;
	}

	record DepartmentRequest(@NotBlank @Size(max = 100) String name) {
	}

	record Department(UUID id, String name) {
	}

	record DoctorRequest(@NotNull UUID userId, @NotNull UUID departmentId, @NotBlank @Size(max = 100) String specialty,
			@NotBlank @Size(max = 50) String licenseNumber, @NotNull @DecimalMin("0") BigDecimal consultationFee) {
	}

	record Doctor(UUID id, String fullName, String department, String specialty, String licenseNumber,
			BigDecimal consultationFee, boolean active) {
	}

	record ScheduleRequest(@Min(1) @Max(7) int dayOfWeek, @NotNull LocalTime startTime, @NotNull LocalTime endTime,
			@Min(5) @Max(120) int slotMinutes) {
	}

	record Schedule(UUID id, int dayOfWeek, LocalTime startTime, LocalTime endTime, int slotMinutes) {
	}

	record LeaveRequest(@NotNull @FutureOrPresent LocalDate leaveDate) {
	}

	record UserOption(UUID id, String fullName) {
	}

	@GetMapping("/departments")
	List<Department> departments() {
		return db.list(Department.class, "select * from departments order by name", params());
	}

	@PostMapping("/departments")
	@PreAuthorize("hasRole('ADMIN')")
	@ResponseStatus(HttpStatus.CREATED)
	void addDepartment(@Valid @RequestBody DepartmentRequest request) {
		db.update("insert into departments (name) values (:name)", params("name", request.name().strip()));
	}

	@GetMapping("/doctors")
	PageResponse<Doctor> doctors(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return db.page(Doctor.class, """
				select d.id, u.full_name, p.name as department, d.specialty, d.license_number, d.consultation_fee, d.active
				from doctors d join users u on u.id = d.user_id join departments p on p.id = d.department_id
				order by u.full_name, d.id""", params(), page, size);
	}

	/** Accounts with the DOCTOR role that do not have a profile yet. */
	@GetMapping("/doctors/unprofiled-users")
	@PreAuthorize("hasRole('ADMIN')")
	List<UserOption> unprofiled() {
		List<UUID> taken = db.list(UUID.class, "select user_id from doctors", params());
		return users.findEnabledByRole(Role.DOCTOR).stream().filter(user -> !taken.contains(user.id()))
				.map(user -> new UserOption(user.id(), user.fullName())).toList();
	}

	@PostMapping("/doctors")
	@PreAuthorize("hasRole('ADMIN')")
	@ResponseStatus(HttpStatus.CREATED)
	void addDoctor(@Valid @RequestBody DoctorRequest r) {
		if (users.find(r.userId()).filter(user -> user.roles().contains(Role.DOCTOR)).isEmpty()) {
			throw new BusinessRuleException("The selected account does not have the DOCTOR role.");
		}
		db.update("""
				insert into doctors (user_id, department_id, specialty, license_number, consultation_fee)
				values (:user, :department, :specialty, :license, :fee)""",
				params("user", r.userId(), "department", r.departmentId(), "specialty", r.specialty().strip(),
						"license", r.licenseNumber().strip(), "fee", r.consultationFee()));
	}

	@GetMapping("/doctors/{id}/schedule")
	List<Schedule> schedule(@PathVariable UUID id) {
		return db.list(Schedule.class,
				"select * from doctor_schedules where doctor_id = :id order by day_of_week, start_time", params("id", id));
	}

	@PostMapping("/doctors/{id}/schedule")
	@PreAuthorize("hasRole('ADMIN')")
	@ResponseStatus(HttpStatus.CREATED)
	void addShift(@PathVariable UUID id, @Valid @RequestBody ScheduleRequest r) {
		if (!r.endTime().isAfter(r.startTime())) {
			throw new BusinessRuleException("The shift must end after it starts.");
		}
		if (db.find(UUID.class, """
				select id from doctor_schedules where doctor_id = :id and day_of_week = :day
				and start_time < :end and end_time > :start limit 1""",
				params("id", id, "day", r.dayOfWeek(), "start", r.startTime(), "end", r.endTime())).isPresent()) {
			throw new BusinessRuleException("This overlaps an existing shift.");
		}
		db.update("""
				insert into doctor_schedules (doctor_id, day_of_week, start_time, end_time, slot_minutes)
				values (:id, :day, :start, :end, :slot)""",
				params("id", id, "day", r.dayOfWeek(), "start", r.startTime(), "end", r.endTime(), "slot", r.slotMinutes()));
	}

	@PostMapping("/doctors/{id}/leaves")
	@PreAuthorize("hasRole('ADMIN')")
	@ResponseStatus(HttpStatus.CREATED)
	void addLeave(@PathVariable UUID id, @Valid @RequestBody LeaveRequest request) {
		db.update("insert into doctor_leaves (doctor_id, leave_date) values (:id, :date)",
				params("id", id, "date", request.leaveDate()));
	}
}
