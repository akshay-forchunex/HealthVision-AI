package com.healthvision.doctor;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What other modules may ask about doctors. */
public interface DoctorDirectory {

	DoctorSummary require(UUID doctorId);

	Optional<DoctorSummary> findByUser(UUID userId);

	/** All slots the doctor works on that day, whether or not they are booked. Empty when on leave. */
	List<Slot> scheduledSlots(UUID doctorId, LocalDate date);
}
