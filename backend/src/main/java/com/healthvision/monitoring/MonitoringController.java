package com.healthvision.monitoring;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.patient.PatientDirectory;
import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.db.Db;
import com.healthvision.shared.error.BusinessRuleException;
import com.healthvision.shared.security.CurrentUser;
import com.healthvision.shared.web.AiServices;
import com.healthvision.ward.AdmissionDirectory;
import com.healthvision.ward.AdmissionRef;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@RestController
@RequestMapping("/api/v1/monitoring")
class MonitoringController {

	private static final Logger log = LoggerFactory.getLogger(MonitoringController.class);
	private static final String WARD_STAFF = "hasAnyRole('NURSE','DOCTOR')";

	private final Db db;
	private final AdmissionDirectory admissions;
	private final PatientDirectory patients;
	private final AuditLog audit;
	private final RestClient detector;

	MonitoringController(Db db, AdmissionDirectory admissions, PatientDirectory patients, AuditLog audit,
			AiServices services, @Value("${healthvision.services.monitoring-url}") String url) {
		this.db = db;
		this.admissions = admissions;
		this.patients = patients;
		this.audit = audit;
		this.detector = services.client(url, Duration.ofSeconds(20));
	}

	record Detected(String posture, double confidence, List<Double> box) {
	}

	record Event(String type, double confidence) {
	}

	record FrameResult(List<Detected> people, List<Event> events) {
	}

	record Alert(UUID id, String type, double confidence, String status, String patientName, String bedLabel,
			OffsetDateTime detectedAt, String acknowledgedBy) {
	}

	/** One camera frame for one admitted, consenting patient. The image is analysed and discarded. */
	@PostMapping(path = "/admissions/{id}/frames", consumes = MediaType.IMAGE_JPEG_VALUE)
	@PreAuthorize(WARD_STAFF)
	FrameResult frame(@PathVariable UUID id, @RequestBody byte[] jpeg) {
		AdmissionRef admission = admissions.requireActive(id);
		if (!patients.require(admission.patientId()).monitoringConsent()) {
			throw new BusinessRuleException("The patient has not consented to camera monitoring.");
		}
		if (jpeg.length > 2_000_000) {
			throw new BusinessRuleException("The frame is larger than 2 MB.");
		}
		FrameResult result;
		try {
			result = detector.post().uri("/v1/streams/{id}/frames", id).contentType(MediaType.IMAGE_JPEG).body(jpeg)
					.retrieve().body(FrameResult.class);
		}
		catch (RestClientException ex) {
			log.warn("Monitoring service call failed: {}", ex.getClass().getSimpleName());
			throw new BusinessRuleException("The monitoring service is not available.");
		}
		for (Event event : result.events()) {
			db.update("""
					insert into monitoring_alerts (admission_id, type, confidence) values (:id, :type, :confidence)
					on conflict (admission_id, type) where status <> 'RESOLVED' do nothing""",
					params("id", id, "type", event.type(), "confidence", event.confidence()));
		}
		return result;
	}

	@GetMapping("/alerts")
	@PreAuthorize("hasAnyRole('NURSE','DOCTOR','ADMIN')")
	List<Alert> alerts() {
		return db.list(Alert.class, """
				select m.id, m.type, m.confidence, m.status, p.first_name || ' ' || p.last_name as patient_name,
					w.name || ' / ' || b.bed_number as bed_label, m.detected_at, u.full_name as acknowledged_by
				from monitoring_alerts m join admissions a on a.id = m.admission_id
				join patients p on p.id = a.patient_id join beds b on b.id = a.bed_id join wards w on w.id = b.ward_id
				left join users u on u.id = m.acknowledged_by
				order by (m.status = 'RESOLVED'), m.detected_at desc limit 50""", params());
	}

	@PostMapping("/alerts/{id}/acknowledge")
	@PreAuthorize(WARD_STAFF)
	void acknowledge(@PathVariable UUID id) {
		if (db.update("""
				update monitoring_alerts set status = 'ACKNOWLEDGED', acknowledged_by = :user
				where id = :id and status = 'NEW'""", params("id", id, "user", CurrentUser.requireId())) == 0) {
			throw new BusinessRuleException("The alert is not waiting to be acknowledged.");
		}
		audit.record("ACKNOWLEDGE", "ALERT", id);
	}

	@PostMapping("/alerts/{id}/resolve")
	@PreAuthorize(WARD_STAFF)
	void resolve(@PathVariable UUID id) {
		if (db.update("""
				update monitoring_alerts set status = 'RESOLVED', resolved_by = :user, resolved_at = now()
				where id = :id and status <> 'RESOLVED'""", params("id", id, "user", CurrentUser.requireId())) == 0) {
			throw new BusinessRuleException("The alert is already resolved.");
		}
		audit.record("RESOLVE", "ALERT", id);
	}
}
