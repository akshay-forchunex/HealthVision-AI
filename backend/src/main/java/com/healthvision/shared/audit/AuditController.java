package com.healthvision.shared.audit;

import com.healthvision.shared.db.Db;
import com.healthvision.shared.web.PageResponse;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit")
@PreAuthorize("hasRole('ADMIN')")
class AuditController {

	private final Db db;

	AuditController(Db db) {
		this.db = db;
	}

	record Entry(UUID id, OffsetDateTime at, String actor, String action, String entity, UUID entityId) {
	}

	@GetMapping
	PageResponse<Entry> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return db.page(Entry.class, """
				select a.id, a.at, u.full_name as actor, a.action, a.entity, a.entity_id
				from audit_logs a left join users u on u.id = a.actor_id order by a.at desc""", Db.params(), page, size);
	}
}
