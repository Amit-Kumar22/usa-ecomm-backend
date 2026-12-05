package com.biharibazaar.api.audit.service;

import com.biharibazaar.api.audit.domain.AuditAction;
import com.biharibazaar.api.audit.dto.AuditLogResponse;
import com.biharibazaar.api.common.web.PageResponse;

import java.time.Instant;

public interface AuditLogService {

    /**
     * Newest first. Every filter is optional.
     */
    PageResponse<AuditLogResponse> search(Filter filter, int page, int size);

    record Filter(String entityType, String entityId, String actorId, AuditAction action, Instant from, Instant to) {
    }
}
