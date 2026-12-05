package com.biharibazaar.api.audit.service;

import com.biharibazaar.api.audit.domain.AuditAction;
import com.biharibazaar.api.audit.dto.AuditLogResponse;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.security.Role;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditLogServiceImpl implements AuditLogService {

    private static final String COLUMNS = "a.public_id, a.created_at, a.actor_public_id, u.email, a.actor_roles, a.action, "
            + "a.entity_type, a.entity_id, a.changes, a.request_method, a.request_path, a.ip_address, a.user_agent, "
            + "a.trace_id";

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> search(Filter filter, int page, int size) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        List<String> where = new ArrayList<>();
        if (filter.entityType() != null && !filter.entityType().isBlank()) {
            where.add("a.entity_type = :entityType");
            params.addValue("entityType", filter.entityType().strip());
        }
        if (filter.entityId() != null && !filter.entityId().isBlank()) {
            where.add("a.entity_id = :entityId");
            params.addValue("entityId", filter.entityId().strip());
        }
        if (filter.actorId() != null && !filter.actorId().isBlank()) {
            where.add("a.actor_public_id = :actorId");
            params.addValue("actorId", filter.actorId().strip());
        }
        if (filter.action() != null) {
            where.add("a.action = :action");
            params.addValue("action", filter.action().name());
        }
        if (filter.from() != null) {
            where.add("a.created_at >= :from");
            params.addValue("from", utc(filter.from()));
        }
        if (filter.to() != null) {
            where.add("a.created_at < :to");
            params.addValue("to", utc(filter.to()));
        }
        String condition = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs a" + condition, params, Long.class);
        params.addValue("limit", size).addValue("offset", (long) page * size);
        List<AuditLogResponse> rows = jdbc.query("SELECT " + COLUMNS + " FROM audit_logs a "
                + "LEFT JOIN users u ON u.public_id = a.actor_public_id" + condition
                + " ORDER BY a.id DESC LIMIT :limit OFFSET :offset", params, (rs, i) -> row(rs));
        return PageResponse.of(new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total));
    }

    private AuditLogResponse row(ResultSet rs) throws SQLException {
        try {
            return new AuditLogResponse(rs.getString(1), rs.getObject(2, LocalDateTime.class).toInstant(ZoneOffset.UTC), rs.getString(3), rs.getString(4),
                    rs.getString(5), AuditAction.valueOf(rs.getString(6)), rs.getString(7), rs.getString(8),
                    objectMapper.readTree(rs.getString(9)), rs.getString(10), rs.getString(11), rs.getString(12),
                    rs.getString(13), rs.getString(14));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored audit changes are not valid JSON", e);
        }
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
