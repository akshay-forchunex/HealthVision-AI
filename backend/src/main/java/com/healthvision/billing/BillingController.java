package com.healthvision.billing;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.patient.PatientDirectory;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.security.CurrentUser;
import com.healthvision.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/billing")
class BillingController {

	private static final String CASHIERS = "hasAnyRole('ADMIN','BILLING_STAFF')";

	private final BillingService billing;
	private final PatientDirectory patients;
	private final Db db;

	BillingController(BillingService billing, PatientDirectory patients, Db db) {
		this.billing = billing;
		this.patients = patients;
		this.db = db;
	}

	record InvoiceRequest(@NotNull UUID patientId) {
	}

	record PaymentRequest(@NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
			@NotNull @Pattern(regexp = "CASH|CARD|UPI|INSURANCE") String method) {
	}

	record Unbilled(UUID id, String patientName, String mrn, long items, BigDecimal amount) {
	}

	record Invoice(UUID id, String number, UUID patientId, String patientName, String status, BigDecimal total,
			BigDecimal paid, OffsetDateTime createdAt) {
	}

	record Line(UUID id, String description, BigDecimal amount) {
	}

	/** One row per patient with charges waiting to be invoiced; the id is the patient's. */
	@GetMapping("/unbilled")
	@PreAuthorize(CASHIERS)
	List<Unbilled> unbilled() {
		return db.list(Unbilled.class, """
				select p.id, p.first_name || ' ' || p.last_name as patient_name, p.mrn, count(*) as items,
					sum(c.amount) as amount
				from charges c join patients p on p.id = c.patient_id where c.invoice_id is null
				group by p.id order by patient_name""", params());
	}

	/** Cashiers see every invoice; patients see their own. */
	@GetMapping("/invoices")
	@PreAuthorize("hasAnyRole('ADMIN','BILLING_STAFF','PATIENT')")
	PageResponse<Invoice> invoices(@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		boolean all = CurrentUser.hasRole("ADMIN") || CurrentUser.hasRole("BILLING_STAFF");
		return db.page(Invoice.class, """
				select i.id, i.number, i.patient_id, p.first_name || ' ' || p.last_name as patient_name, i.status,
					i.total, i.paid, i.created_at
				from invoices i join patients p on p.id = i.patient_id
				where (:all or p.user_id = :user) order by i.created_at desc, i.id""",
				params("all", all, "user", CurrentUser.requireId()), page, size);
	}

	@GetMapping("/invoices/{id}/lines")
	@PreAuthorize("hasAnyRole('ADMIN','BILLING_STAFF','PATIENT')")
	List<Line> lines(@PathVariable UUID id) {
		UUID patient = db.require(UUID.class, "select patient_id from invoices where id = :id", params("id", id), "Invoice");
		if (CurrentUser.hasRole("PATIENT")) {
			patients.requireAccess(patient);
		}
		return db.list(Line.class, "select id, description, amount from charges where invoice_id = :id order by created_at",
				params("id", id));
	}

	@PostMapping("/invoices")
	@PreAuthorize(CASHIERS)
	@ResponseStatus(HttpStatus.CREATED)
	void create(@Valid @RequestBody InvoiceRequest request) {
		billing.createInvoice(request.patientId());
	}

	@PostMapping("/invoices/{id}/payments")
	@PreAuthorize(CASHIERS)
	@ResponseStatus(HttpStatus.CREATED)
	void pay(@PathVariable UUID id, @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9-]{8,64}") String key,
			@Valid @RequestBody PaymentRequest request) {
		billing.pay(id, request.amount(), request.method(), key);
	}

	@PostMapping("/invoices/{id}/void")
	@PreAuthorize(CASHIERS)
	void voidInvoice(@PathVariable UUID id) {
		billing.voidInvoice(id);
	}
}
