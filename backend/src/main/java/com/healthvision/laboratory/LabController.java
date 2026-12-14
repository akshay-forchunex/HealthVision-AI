package com.healthvision.laboratory;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.billing.ChargeRecorder;
import com.healthvision.emr.ClinicalRecords;
import com.healthvision.emr.EncounterRef;
import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.error.BusinessRuleException;
import com.healthvision.shared.security.CurrentUser;
import com.healthvision.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/lab")
class LabController {

	private static final String TECHNICIANS = "hasRole('LAB_TECHNICIAN')";

	private final Db db;
	private final ClinicalRecords records;
	private final ChargeRecorder billing;
	private final AuditLog audit;

	LabController(Db db, ClinicalRecords records, ChargeRecorder billing, AuditLog audit) {
		this.db = db;
		this.records = records;
		this.billing = billing;
		this.audit = audit;
	}

	record TestRequest(@NotBlank @Size(max = 120) String name, @Size(max = 30) String unit, BigDecimal refLow,
			BigDecimal refHigh, BigDecimal criticalLow, BigDecimal criticalHigh,
			@NotNull @DecimalMin("0") BigDecimal price) {
	}

	record LabTest(UUID id, String name, String unit, BigDecimal refLow, BigDecimal refHigh, BigDecimal criticalLow,
			BigDecimal criticalHigh, BigDecimal price) {
	}

	record OrderRequest(@NotNull UUID encounterId, @NotNull UUID testId) {
	}

	record ResultRequest(BigDecimal resultValue, @Size(max = 500) String resultText) {
	}

	record Order(UUID id, String patientName, String mrn, String testName, String unit, BigDecimal refLow,
			BigDecimal refHigh, String status, BigDecimal resultValue, String resultText, String flag,
			OffsetDateTime orderedAt) {
	}

	record Range(BigDecimal refLow, BigDecimal refHigh, BigDecimal criticalLow, BigDecimal criticalHigh) {
	}

	@GetMapping("/tests")
	List<LabTest> tests() {
		return db.list(LabTest.class, "select * from lab_tests order by name", params());
	}

	@PostMapping("/tests")
	@PreAuthorize("hasAnyRole('ADMIN','LAB_TECHNICIAN')")
	@ResponseStatus(HttpStatus.CREATED)
	void addTest(@Valid @RequestBody TestRequest r) {
		db.update("""
				insert into lab_tests (name, unit, ref_low, ref_high, critical_low, critical_high, price)
				values (:name, :unit, :low, :high, :clow, :chigh, :price)""",
				params("name", r.name().strip(), "unit", r.unit(), "low", r.refLow(), "high", r.refHigh(),
						"clow", r.criticalLow(), "chigh", r.criticalHigh(), "price", r.price()));
	}

	/** Lab staff and clinicians see all orders; patients see their own verified results. */
	@GetMapping("/orders")
	@PreAuthorize("hasAnyRole('LAB_TECHNICIAN','DOCTOR','NURSE','PATIENT')")
	PageResponse<Order> orders(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		boolean staff = CurrentUser.hasRole("LAB_TECHNICIAN") || CurrentUser.hasRole("DOCTOR")
				|| CurrentUser.hasRole("NURSE");
		return db.page(Order.class, """
				select o.id, p.first_name || ' ' || p.last_name as patient_name, p.mrn, t.name as test_name, t.unit,
					t.ref_low, t.ref_high, o.status, o.result_value, o.result_text, o.flag, o.ordered_at
				from lab_orders o join patients p on p.id = o.patient_id join lab_tests t on t.id = o.test_id
				where (:staff or (p.user_id = :user and o.status = 'VERIFIED'))
				order by (o.status = 'VERIFIED'), o.ordered_at desc, o.id""",
				params("staff", staff, "user", CurrentUser.requireId()), page, size);
	}

	@PostMapping("/orders")
	@PreAuthorize("hasRole('DOCTOR')")
	@ResponseStatus(HttpStatus.CREATED)
	@Transactional
	void order(@Valid @RequestBody OrderRequest request) {
		EncounterRef encounter = records.requireEncounter(request.encounterId());
		if (!"OPEN".equals(encounter.status())) {
			throw new BusinessRuleException("The encounter is closed.");
		}
		LabTest test = db.require(LabTest.class, "select * from lab_tests where id = :id", params("id", request.testId()),
				"Lab test");
		UUID id = db.insert("""
				insert into lab_orders (encounter_id, patient_id, test_id) values (:encounter, :patient, :test)
				returning id""",
				params("encounter", encounter.id(), "patient", encounter.patientId(), "test", test.id()));
		billing.charge(encounter.patientId(), "LAB", id, "Lab test: " + test.name(), test.price());
		audit.record("ORDER", "LAB_ORDER", id);
	}

	@PostMapping("/orders/{id}/collect")
	@PreAuthorize(TECHNICIANS)
	@Transactional
	void collect(@PathVariable UUID id) {
		move(id, "ORDERED", "COLLECTED");
	}

	@PostMapping("/orders/{id}/result")
	@PreAuthorize(TECHNICIANS)
	@Transactional
	void result(@PathVariable UUID id, @Valid @RequestBody ResultRequest r) {
		if (r.resultValue() == null && (r.resultText() == null || r.resultText().isBlank())) {
			throw new BusinessRuleException("Enter a value or a text result.");
		}
		Range range = db.require(Range.class, """
				select t.ref_low, t.ref_high, t.critical_low, t.critical_high
				from lab_orders o join lab_tests t on t.id = o.test_id where o.id = :id""", params("id", id), "Lab order");
		move(id, "COLLECTED", "RESULTED");
		db.update("update lab_orders set result_value = :value, result_text = :text, flag = :flag where id = :id",
				params("id", id, "value", r.resultValue(), "text", r.resultText(), "flag", flag(r.resultValue(), range)));
	}

	@PostMapping("/orders/{id}/verify")
	@PreAuthorize(TECHNICIANS)
	@Transactional
	void verify(@PathVariable UUID id) {
		move(id, "RESULTED", "VERIFIED");
		db.update("update lab_orders set verified_by = :user, verified_at = now() where id = :id",
				params("id", id, "user", CurrentUser.requireId()));
	}

	private void move(UUID id, String from, String to) {
		if (db.update("update lab_orders set status = :to where id = :id and status = :from",
				params("id", id, "from", from, "to", to)) == 0) {
			throw new BusinessRuleException("The order is not in the " + from + " state.");
		}
		audit.record(to, "LAB_ORDER", id);
	}

	private static String flag(BigDecimal value, Range range) {
		if (value == null) {
			return null;
		}
		if (below(value, range.criticalLow()) || below(range.criticalHigh(), value)) {
			return "CRITICAL";
		}
		if (below(value, range.refLow())) {
			return "LOW";
		}
		return below(range.refHigh(), value) ? "HIGH" : "NORMAL";
	}

	private static boolean below(BigDecimal a, BigDecimal b) {
		return a != null && b != null && a.compareTo(b) < 0;
	}
}
