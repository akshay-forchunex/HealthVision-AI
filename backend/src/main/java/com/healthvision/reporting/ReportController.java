package com.healthvision.reporting;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.shared.db.Db;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only figures. Reporting is the one place allowed to query across every module's tables. */
@RestController
@RequestMapping("/api/v1/reports")
@PreAuthorize("hasRole('ADMIN')")
class ReportController {

	private final Db db;

	ReportController(Db db) {
		this.db = db;
	}

	record Totals(long patients, long appointmentsToday, long admitted, long beds, long occupiedBeds, long pendingLab,
			long pendingPrescriptions, BigDecimal outstanding, BigDecimal collected, long openAlerts) {
	}

	record Count(String label, long value) {
	}

	record DailyRevenue(LocalDate day, BigDecimal amount) {
	}

	record Dashboard(Totals totals, List<Count> appointmentsByStatus, List<DailyRevenue> revenue) {
	}

	/** {@code collected} and {@code revenue} cover the last 30 days. */
	@GetMapping("/dashboard")
	Dashboard dashboard() {
		return new Dashboard(db.require(Totals.class, """
				select (select count(*) from patients) as patients,
					(select count(*) from appointments where starts_at::date = current_date) as appointments_today,
					(select count(*) from admissions where status = 'ADMITTED') as admitted,
					(select count(*) from beds) as beds,
					(select count(*) from beds where status = 'OCCUPIED') as occupied_beds,
					(select count(*) from lab_orders where status <> 'VERIFIED') as pending_lab,
					(select count(*) from prescriptions where status = 'ACTIVE') as pending_prescriptions,
					(select coalesce(sum(total - paid), 0) from invoices where status <> 'VOID') as outstanding,
					(select coalesce(sum(amount), 0) from payments where paid_at > now() - interval '30 days') as collected,
					(select count(*) from monitoring_alerts where status <> 'RESOLVED') as open_alerts""",
				params(), "Totals"),
				db.list(Count.class, "select status as label, count(*) as value from appointments group by status order by 1",
						params()),
				db.list(DailyRevenue.class, """
						select paid_at::date as day, sum(amount) as amount from payments
						where paid_at > now() - interval '30 days' group by 1 order by 1""", params()));
	}
}
