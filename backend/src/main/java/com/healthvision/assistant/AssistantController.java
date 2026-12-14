package com.healthvision.assistant;

import com.healthvision.emr.ClinicalRecords;
import com.healthvision.patient.PatientDirectory;
import com.healthvision.shared.audit.AuditLog;
import com.healthvision.shared.security.CurrentUser;
import com.healthvision.shared.web.AiServices;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@RestController
@RequestMapping("/api/v1/assistant")
@PreAuthorize("hasAnyRole('DOCTOR','NURSE')")
class AssistantController {

	private static final Logger log = LoggerFactory.getLogger(AssistantController.class);

	private final PatientDirectory patients;
	private final ClinicalRecords records;
	private final AuditLog audit;
	private final MongoTemplate mongo;
	private final RestClient assistant;

	AssistantController(PatientDirectory patients, ClinicalRecords records, AuditLog audit, MongoTemplate mongo,
			AiServices services, @Value("${healthvision.services.assistant-url}") String url) {
		this.patients = patients;
		this.records = records;
		this.audit = audit;
		this.mongo = mongo;
		this.assistant = services.client(url, Duration.ofSeconds(100));
	}

	record AskRequest(@NotNull UUID patientId, @NotBlank @Size(max = 2000) String question) {
	}

	record ServiceQuestion(String question, String record) {
	}

	record ServiceAnswer(String answer, String model) {
	}

	/** {@code answer} is null when no language model answered; the record summary is always returned. */
	record Reply(String answer, String model, String record) {
	}

	record Conversation(UUID userId, UUID patientId, String question, String answer, String model, Instant at) {
	}

	@PostMapping("/ask")
	Reply ask(@Valid @RequestBody AskRequest request) {
		patients.require(request.patientId());
		// The history carries no name, MRN or date of birth. Free text in it could still identify someone.
		String history = records.historyOf(request.patientId());
		audit.record("ASSISTANT_QUERY", "PATIENT", request.patientId());

		ServiceAnswer answer = null;
		try {
			answer = assistant.post().uri("/v1/ask").contentType(MediaType.APPLICATION_JSON)
					.body(new ServiceQuestion(request.question(), history)).retrieve().body(ServiceAnswer.class);
		}
		catch (RestClientException ex) {
			log.warn("Assistant service call failed: {}", ex.getClass().getSimpleName());
		}
		if (answer == null) {
			return new Reply(null, null, history);
		}
		mongo.insert(new Conversation(CurrentUser.requireId(), request.patientId(), request.question(),
				answer.answer(), answer.model(), Instant.now()), "ai_conversations");
		return new Reply(answer.answer(), answer.model(), history);
	}
}
