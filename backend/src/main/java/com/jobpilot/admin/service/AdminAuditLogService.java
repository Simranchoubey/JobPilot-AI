package com.jobpilot.admin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AdminAuditLogService {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AdminAuditLogService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public void record(
            UUID actorId,
            String actorEmail,
            String actionType,
            String entityType,
            UUID entityId,
            Map<String, Object> details) {
        jdbc.update("""
                INSERT INTO admin_audit_logs (
                    actor_user_id, actor_email, action_type, entity_type, entity_id, details
                ) VALUES (?, ?, ?, ?, ?, ?::jsonb)
                """, actorId, actorEmail, actionType, entityType, entityId, writeJson(details));
    }

    private String writeJson(Map<String, Object> details) {
        try {
            return objectMapper.writeValueAsString(details);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Admin audit details could not be serialized.", exception);
        }
    }
}
