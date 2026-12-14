package com.healthvision.billing;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.error.BusinessRuleException;
import com.healthvision.shared.error.ConflictException;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class BillingService implements ChargeRecorder {

	private final Db db;
	private final AuditLog audit;

	BillingService(Db db, AuditLog audit) {
		this.db = db;
		this.audit = audit;
	}

	@Override
	public void charge(UUID patientId, String sourceType, UUID sourceId, String description, BigDecimal amount) {
		db.update("""
				insert into charges (patient_id, source_type, source_id, description, amount)
				values (:patient, :type, :source, :description, :amount) on conflict (source_type, source_id) do nothing""",
				params("patient", patientId, "type", sourceType, "source", sourceId, "description", description,
						"amount", amount));
	}

	/** Puts every unbilled charge of the patient onto a new invoice. */
	UUID createInvoice(UUID patientId) {
		// Lock the patient row so two cashiers cannot bill the same charges.
		db.require(UUID.class, "select id from patients where id = :id for update", params("id", patientId), "Patient");
		BigDecimal total = db.require(BigDecimal.class,
				"select coalesce(sum(amount), 0) from charges where patient_id = :id and invoice_id is null",
				params("id", patientId), "Charges");
		if (total.signum() == 0) {
			throw new BusinessRuleException("There is nothing to bill for this patient.");
		}
		UUID id = db.insert("insert into invoices (patient_id, total) values (:patient, :total) returning id",
				params("patient", patientId, "total", total));
		db.update("update charges set invoice_id = :invoice where patient_id = :patient and invoice_id is null",
				params("invoice", id, "patient", patientId));
		audit.record("ISSUE", "INVOICE", id);
		return id;
	}

	record Balance(BigDecimal total, BigDecimal paid, String status) {
	}

	void pay(UUID invoiceId, BigDecimal amount, String method, String idempotencyKey) {
		Balance balance = db.require(Balance.class, "select total, paid, status from invoices where id = :id for update",
				params("id", invoiceId), "Invoice");
		var previous = db.find(UUID.class, "select invoice_id from payments where idempotency_key = :key",
				params("key", idempotencyKey));
		if (previous.isPresent()) {
			if (!previous.get().equals(invoiceId)) {
				throw new ConflictException("This idempotency key was used for another invoice.");
			}
			return; // A retry of a payment that already succeeded.
		}
		if ("VOID".equals(balance.status()) || amount.compareTo(balance.total().subtract(balance.paid())) > 0) {
			throw new BusinessRuleException("The payment is more than the outstanding balance.");
		}
		db.update("insert into payments (invoice_id, amount, method, idempotency_key) values (:id, :amount, :method, :key)",
				params("id", invoiceId, "amount", amount, "method", method, "key", idempotencyKey));
		db.update("""
				update invoices set paid = paid + :amount,
					status = case when paid + :amount >= total then 'PAID' else 'PARTIALLY_PAID' end
				where id = :id""", params("id", invoiceId, "amount", amount));
		audit.record("PAYMENT", "INVOICE", invoiceId);
	}

	void voidInvoice(UUID invoiceId) {
		int changed = db.update("update invoices set status = 'VOID' where id = :id and status = 'ISSUED'",
				params("id", invoiceId));
		if (changed == 0) {
			throw new BusinessRuleException("Only an unpaid invoice can be voided.");
		}
		db.update("update charges set invoice_id = null where invoice_id = :id", params("id", invoiceId));
		audit.record("VOID", "INVOICE", invoiceId);
	}
}
