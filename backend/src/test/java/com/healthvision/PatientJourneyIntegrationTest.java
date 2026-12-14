package com.healthvision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** One patient from registration to a paid bill, through every module. */
class PatientJourneyIntegrationTest extends IntegrationTest {

	private String admin;

	@Test
	void registrationToPaidBill() throws Exception {
		admin = adminToken();
		String reception = tokenFor("RECEPTIONIST");
		String nurse = tokenFor("NURSE");
		String lab = tokenFor("LAB_TECHNICIAN");
		String pharmacist = tokenFor("PHARMACIST");
		String cashier = tokenFor("BILLING_STAFF");
		createUser("doctor-journey@test.local", "DOCTOR");
		String doctor = login("doctor-journey@test.local", PASSWORD);

		// Set-up: department, doctor profile, schedule, medicine stock, lab test, ward and bed.
		ok(admin, "/api/v1/departments", "{\"name\":\"General Medicine\"}");
		String departmentId = first(admin, "/api/v1/departments", "$[0].id");
		String userId = first(admin, "/api/v1/doctors/unprofiled-users", "$[0].id");
		ok(admin, "/api/v1/doctors", """
				{"userId":"%s","departmentId":"%s","specialty":"Physician","licenseNumber":"LIC-1","consultationFee":500}"""
				.formatted(userId, departmentId));
		String doctorId = first(admin, "/api/v1/doctors", "$.content[0].id");
		LocalDate day = LocalDate.now().plusDays(1);
		ok(admin, "/api/v1/doctors/" + doctorId + "/schedule",
				"{\"dayOfWeek\":%d,\"startTime\":\"09:00\",\"endTime\":\"11:00\",\"slotMinutes\":30}"
						.formatted(day.getDayOfWeek().getValue()));
		ok(admin, "/api/v1/pharmacy/medicines", "{\"name\":\"Paracetamol 500\",\"unitPrice\":2,\"reorderLevel\":5}");
		ok(admin, "/api/v1/pharmacy/medicines", "{\"name\":\"Penicillin V\",\"unitPrice\":5,\"reorderLevel\":5}");
		List<String> medicineIds = JsonPath.read(body(admin, "/api/v1/pharmacy/medicines"), "$[*].id");
		ok(admin, "/api/v1/pharmacy/batches",
				"{\"medicineId\":\"%s\",\"batchNo\":\"B1\",\"expiryDate\":\"%s\",\"quantity\":100}"
						.formatted(medicineIds.get(0), day.plusYears(1)));
		ok(admin, "/api/v1/lab/tests",
				"{\"name\":\"Haemoglobin\",\"unit\":\"g/dL\",\"refLow\":12,\"refHigh\":16,\"criticalLow\":7,\"price\":200}");
		String testId = first(admin, "/api/v1/lab/tests", "$[0].id");
		ok(admin, "/api/v1/wards", "{\"name\":\"Ward A\",\"dailyRate\":1000}");
		String wardId = first(admin, "/api/v1/wards", "$[0].id");
		ok(admin, "/api/v1/beds", "{\"wardId\":\"%s\",\"bedNumber\":\"1\"}".formatted(wardId));
		String bedId = first(admin, "/api/v1/beds", "$[0].id");

		// Registration and booking.
		String patient = """
				{"firstName":"Asha","lastName":"Test","dateOfBirth":"1990-05-01","gender":"FEMALE","phone":"+91 9000000000",
				"monitoringConsent":true}""";
		ok(reception, "/api/v1/patients", patient);
		fails(reception, "/api/v1/patients", patient, 409);
		String patientId = first(reception, "/api/v1/patients?q=asha", "$.content[0].id");
		ok(nurse, "/api/v1/patients/" + patientId + "/allergies", "{\"substance\":\"penicillin\",\"severity\":\"SEVERE\"}");

		String startsAt = first(reception, "/api/v1/doctors/" + doctorId + "/slots?date=" + day, "$[0].startsAt");
		String booking = "{\"patientId\":\"%s\",\"doctorId\":\"%s\",\"startsAt\":\"%s\"}"
				.formatted(patientId, doctorId, startsAt);
		ok(reception, "/api/v1/appointments", booking);
		fails(reception, "/api/v1/appointments", booking, 422);
		String appointmentId = first(reception, "/api/v1/appointments", "$.content[0].id");
		ok(reception, "/api/v1/appointments/" + appointmentId + "/check-in", "{}");

		// Consultation.
		String encounterId = JsonPath.read(mvc.perform(json(post("/api/v1/encounters"), nurse,
				"{\"appointmentId\":\"%s\",\"chiefComplaint\":\"Fever\"}".formatted(appointmentId)))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
		String encounter = "/api/v1/encounters/" + encounterId;
		ok(nurse, encounter + "/vitals", "{\"temperatureC\":38.5,\"pulse\":96}");
		ok(doctor, encounter + "/diagnoses", "{\"description\":\"Viral fever\"}");
		ok(doctor, encounter + "/notes", "{\"text\":\"Rest and fluids.\"}");
		String noteId = first(doctor, encounter, "$.notes[0].id");
		ok(doctor, "/api/v1/notes/" + noteId + "/sign", "{}");
		String allergic = """
				{"items":[{"medicineId":"%s","medicineName":"Penicillin V","dosage":"250mg","frequency":"daily",
				"durationDays":3,"quantity":3}]}""".formatted(medicineIds.get(1));
		fails(doctor, encounter + "/prescriptions", allergic, 422);
		ok(doctor, encounter + "/prescriptions", """
				{"items":[{"medicineId":"%s","medicineName":"Paracetamol 500","dosage":"500mg","frequency":"3 a day",
				"durationDays":3,"quantity":9}]}""".formatted(medicineIds.get(0)));
		ok(doctor, "/api/v1/lab/orders", "{\"encounterId\":\"%s\",\"testId\":\"%s\"}".formatted(encounterId, testId));
		ok(doctor, encounter + "/close", "{}");
		fails(doctor, encounter + "/diagnoses", "{\"description\":\"late\"}", 422);

		// Laboratory and pharmacy.
		String orderId = first(lab, "/api/v1/lab/orders", "$.content[0].id");
		ok(lab, "/api/v1/lab/orders/" + orderId + "/collect", "{}");
		ok(lab, "/api/v1/lab/orders/" + orderId + "/result", "{\"resultValue\":6.5}");
		ok(lab, "/api/v1/lab/orders/" + orderId + "/verify", "{}");
		assertThat((String) first(doctor, "/api/v1/lab/orders", "$.content[0].flag")).isEqualTo("CRITICAL");
		String prescriptionId = first(pharmacist, "/api/v1/pharmacy/queue", "$[0].id");
		ok(pharmacist, "/api/v1/pharmacy/prescriptions/" + prescriptionId + "/dispense", "{}");
		fails(pharmacist, "/api/v1/pharmacy/prescriptions/" + prescriptionId + "/dispense", "{}", 422);
		List<Integer> stock = JsonPath.read(body(admin, "/api/v1/pharmacy/medicines"),
				"$[?(@.name=='Paracetamol 500')].stock");
		assertThat(stock).containsExactly(91);

		// Admission, nursing and discharge.
		String admit = "{\"patientId\":\"%s\",\"doctorId\":\"%s\",\"bedId\":\"%s\",\"reason\":\"Observation\"}"
				.formatted(patientId, doctorId, bedId);
		ok(doctor, "/api/v1/admissions", admit);
		fails(doctor, "/api/v1/admissions", admit, 409);
		String admissionId = first(nurse, "/api/v1/admissions", "$[0].id");
		String chart = "/api/v1/nursing/admissions/" + admissionId;
		ok(nurse, chart + "/tasks", "{\"title\":\"Check temperature\",\"dueAt\":\"%sT10:00:00Z\"}".formatted(day));
		String itemId = first(nurse, chart + "/chart", "$.medications[0].id");
		ok(nurse, chart + "/medications", "{\"prescriptionItemId\":\"%s\"}".formatted(itemId));
		ok(doctor, "/api/v1/admissions/" + admissionId + "/discharge", "{\"summary\":\"Recovered.\"}");
		assertThat((String) first(nurse, "/api/v1/beds", "$[0].status")).isEqualTo("CLEANING");

		// Billing: 500 consultation + 200 lab + 18 medicine + 1000 bed.
		ok(cashier, "/api/v1/billing/invoices", "{\"patientId\":\"%s\"}".formatted(patientId));
		String invoiceId = first(cashier, "/api/v1/billing/invoices", "$.content[0].id");
		assertThat(((Number) first(cashier, "/api/v1/billing/invoices", "$.content[0].total")).doubleValue())
				.isEqualTo(1718.0);
		for (int retry = 0; retry < 2; retry++) {
			mvc.perform(json(post("/api/v1/billing/invoices/" + invoiceId + "/payments"), cashier,
					"{\"amount\":1718,\"method\":\"UPI\"}").header("Idempotency-Key", "journey-key-0001"))
					.andExpect(status().isCreated());
		}
		assertThat((String) first(cashier, "/api/v1/billing/invoices", "$.content[0].status")).isEqualTo("PAID");

		assertThat((Integer) first(admin, "/api/v1/reports/dashboard", "$.totals.patients")).isPositive();
		assertThat((Integer) first(admin, "/api/v1/audit", "$.totalElements")).isPositive();
	}

	private void ok(String token, String path, String body) throws Exception {
		mvc.perform(json(post(path), token, body)).andExpect(status().is2xxSuccessful());
	}

	private void fails(String token, String path, String body, int expected) throws Exception {
		mvc.perform(json(post(path), token, body)).andExpect(status().is(expected));
	}

	private String body(String token, String path) throws Exception {
		return mvc.perform(auth(get(path), token)).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString();
	}

	private <T> T first(String token, String path, String jsonPath) throws Exception {
		return JsonPath.read(body(token, path), jsonPath);
	}
}
