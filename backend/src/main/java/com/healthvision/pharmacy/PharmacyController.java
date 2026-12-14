package com.healthvision.pharmacy;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.billing.ChargeRecorder;
import com.healthvision.emr.ClinicalRecords;
import com.healthvision.emr.PrescriptionLine;
import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.error.BusinessRuleException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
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
@RequestMapping("/api/v1/pharmacy")
class PharmacyController {

	private static final String PHARMACY = "hasAnyRole('ADMIN','PHARMACIST')";

	private final Db db;
	private final ClinicalRecords records;
	private final ChargeRecorder billing;
	private final AuditLog audit;

	PharmacyController(Db db, ClinicalRecords records, ChargeRecorder billing, AuditLog audit) {
		this.db = db;
		this.records = records;
		this.billing = billing;
		this.audit = audit;
	}

	record MedicineRequest(@NotBlank @Size(max = 150) String name, @NotNull @DecimalMin("0") BigDecimal unitPrice,
			@Min(0) int reorderLevel) {
	}

	record BatchRequest(@NotNull UUID medicineId, @NotBlank @Size(max = 50) String batchNo,
			@NotNull @Future LocalDate expiryDate, @Min(1) int quantity) {
	}

	record Medicine(UUID id, String name, BigDecimal unitPrice, int reorderLevel, long stock, boolean lowStock,
			LocalDate nextExpiry) {
	}

	record Waiting(UUID id, String patientName, String mrn, OffsetDateTime createdAt, String medicines) {
	}

	record Batch(UUID id, int quantity) {
	}

	/** Stock counts exclude expired batches. */
	@GetMapping("/medicines")
	@PreAuthorize("hasAnyRole('ADMIN','PHARMACIST','DOCTOR')")
	List<Medicine> medicines() {
		return db.list(Medicine.class, """
				select m.id, m.name, m.unit_price, m.reorder_level, coalesce(sum(b.quantity), 0) as stock,
					coalesce(sum(b.quantity), 0) <= m.reorder_level as low_stock,
					min(b.expiry_date) filter (where b.quantity > 0) as next_expiry
				from medicines m left join medicine_batches b on b.medicine_id = m.id and b.expiry_date > current_date
				group by m.id order by m.name""", params());
	}

	@PostMapping("/medicines")
	@PreAuthorize(PHARMACY)
	@ResponseStatus(HttpStatus.CREATED)
	void addMedicine(@Valid @RequestBody MedicineRequest r) {
		db.update("insert into medicines (name, unit_price, reorder_level) values (:name, :price, :level)",
				params("name", r.name().strip(), "price", r.unitPrice(), "level", r.reorderLevel()));
	}

	@PostMapping("/batches")
	@PreAuthorize(PHARMACY)
	@ResponseStatus(HttpStatus.CREATED)
	void receive(@Valid @RequestBody BatchRequest r) {
		db.update("""
				insert into medicine_batches (medicine_id, batch_no, expiry_date, quantity)
				values (:medicine, :batch, :expiry, :quantity)""",
				params("medicine", r.medicineId(), "batch", r.batchNo().strip(), "expiry", r.expiryDate(),
						"quantity", r.quantity()));
	}

	@GetMapping("/queue")
	@PreAuthorize(PHARMACY)
	List<Waiting> queue() {
		return db.list(Waiting.class, """
				select r.id, p.first_name || ' ' || p.last_name as patient_name, p.mrn, r.created_at,
					string_agg(i.medicine_name || ' x' || i.quantity, ', ' order by i.medicine_name) as medicines
				from prescriptions r join patients p on p.id = r.patient_id
				join prescription_items i on i.prescription_id = r.id
				where r.status = 'ACTIVE' group by r.id, p.id order by r.created_at""", params());
	}

	/** Takes stock from the batches expiring first. Any shortage rolls the whole dispensing back. */
	@PostMapping("/prescriptions/{id}/dispense")
	@PreAuthorize("hasRole('PHARMACIST')")
	@Transactional
	void dispense(@PathVariable UUID id) {
		UUID patient = records.patientOfPrescription(id);
		records.markDispensed(id);
		for (PrescriptionLine line : records.linesOf(id)) {
			if (line.medicineId() == null) {
				continue;
			}
			int needed = line.quantity();
			for (Batch batch : db.list(Batch.class, """
					select id, quantity from medicine_batches
					where medicine_id = :medicine and quantity > 0 and expiry_date > current_date
					order by expiry_date, id for update""", params("medicine", line.medicineId()))) {
				int taken = Math.min(needed, batch.quantity());
				db.update("update medicine_batches set quantity = quantity - :taken where id = :id",
						params("id", batch.id(), "taken", taken));
				needed -= taken;
				if (needed == 0) {
					break;
				}
			}
			if (needed > 0) {
				throw new BusinessRuleException("Not enough stock of " + line.medicineName() + ".");
			}
			BigDecimal price = db.require(BigDecimal.class, "select unit_price from medicines where id = :id",
					params("id", line.medicineId()), "Medicine");
			billing.charge(patient, "PHARMACY", line.id(), line.medicineName() + " x" + line.quantity(),
					price.multiply(BigDecimal.valueOf(line.quantity())));
		}
		audit.record("DISPENSE", "PRESCRIPTION", id);
	}
}
