package com.healthvision.emr;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** Free-text note. Once signed, its text is frozen and only addenda may be added. */
@Document("clinical_notes")
class ClinicalNote {

	record Addendum(String author, String text, Instant at) {
	}

	@Id
	String id;
	@Version
	Long version;
	@Indexed
	UUID encounterId;
	UUID authorId;
	String author;
	String text;
	Instant createdAt;
	Instant signedAt;
	List<Addendum> addenda = new ArrayList<>();
}
