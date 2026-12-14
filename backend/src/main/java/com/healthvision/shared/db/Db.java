package com.healthvision.shared.db;

import com.healthvision.shared.error.ResourceNotFoundException;
import com.healthvision.shared.web.PageResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Small helpers over {@link JdbcClient} for the SQL-first business modules. */
@Component
public class Db {

	private final JdbcClient jdbc;

	Db(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Named parameters as alternating name/value pairs. Unlike Map.of, values may be null. */
	public static Map<String, Object> params(Object... pairs) {
		Map<String, Object> map = new LinkedHashMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			map.put((String) pairs[i], pairs[i + 1]);
		}
		return map;
	}

	public <T> List<T> list(Class<T> type, String sql, Map<String, Object> params) {
		return jdbc.sql(sql).params(params).query(type).list();
	}

	public <T> Optional<T> find(Class<T> type, String sql, Map<String, Object> params) {
		return jdbc.sql(sql).params(params).query(type).optional();
	}

	public <T> T require(Class<T> type, String sql, Map<String, Object> params, String what) {
		return find(type, sql, params).orElseThrow(() -> new ResourceNotFoundException(what + " not found"));
	}

	public <T> PageResponse<T> page(Class<T> type, String sql, Map<String, Object> params, int page, int size) {
		int limit = Math.clamp(size, 1, 100);
		int number = Math.max(page, 0);
		long total = jdbc.sql("select count(*) from (" + sql + ") counted").params(params).query(Long.class).single();
		Map<String, Object> paged = new LinkedHashMap<>(params);
		paged.put("pageLimit", limit);
		paged.put("pageOffset", (long) number * limit);
		List<T> content = list(type, sql + " limit :pageLimit offset :pageOffset", paged);
		return new PageResponse<>(content, number, limit, total, (int) Math.ceilDiv(total, limit));
	}

	/** Runs an insert ending in {@code returning id}. */
	public UUID insert(String sql, Map<String, Object> params) {
		return jdbc.sql(sql).params(params).query(UUID.class).single();
	}

	public int update(String sql, Map<String, Object> params) {
		return jdbc.sql(sql).params(params).update();
	}
}
