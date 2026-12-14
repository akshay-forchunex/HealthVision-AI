package com.healthvision.shared.audit;

import static com.healthvision.shared.db.Db.params;

import com.healthvision.shared.db.Db;
import com.healthvision.shared.security.CurrentUser;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Records who viewed or changed sensitive data. Stores identifiers only, never clinical content. */
@Component
public class AuditLog {

	private final Db db;

	AuditLog(Db db) {
		this.db = db;
	}

	public void record(String action, String entity, UUID entityId) {
		db.update("insert into audit_logs (actor_id, action, entity, entity_id) values (:actor, :action, :entity, :id)",
				params("actor", CurrentUser.id().orElse(null), "action", action, "entity", entity, "id", entityId));
	}
}
