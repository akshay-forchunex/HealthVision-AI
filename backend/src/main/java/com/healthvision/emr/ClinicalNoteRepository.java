package com.healthvision.emr;

import java.util.List;
import java.util.UUID;
import org.springframework.data.mongodb.repository.MongoRepository;

interface ClinicalNoteRepository extends MongoRepository<ClinicalNote, String> {

	List<ClinicalNote> findByEncounterIdOrderByCreatedAt(UUID encounterId);
}
