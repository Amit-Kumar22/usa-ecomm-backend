package com.biharibazaar.api.common.sequence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Year;
import java.time.ZoneId;

/**
 * Human-readable document numbers such as {@code PO-2026-000042}. The counter is incremented with
 * MySQL's {@code LAST_INSERT_ID(expr)} idiom in a single statement, so concurrent callers always get
 * distinct values. Numbers are allocated in their own transaction: a rolled-back document leaves a
 * gap, which is normal for business documents.
 */
@Component
@RequiredArgsConstructor
public class DocumentNumberService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");

    private final JdbcTemplate jdbc;
    private final Clock clock;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String next(DocumentType type) {
        int updated = jdbc.update("UPDATE document_sequences SET next_value = LAST_INSERT_ID(next_value + 1) WHERE name = ?",
                type.name());
        if (updated != 1) {
            throw new IllegalStateException("No document sequence named " + type.name());
        }
        Long value = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        return String.format("%s-%d-%06d", type.prefix(), Year.now(clock.withZone(BUSINESS_ZONE)).getValue(), value);
    }

    public enum DocumentType {
        PURCHASE_ORDER("PO"),
        GOODS_RECEIPT("GRN"),
        SUPPLIER("SUP"),
        ORDER("ORD"),
        INVOICE("INV");

        private final String prefix;

        DocumentType(String prefix) {
            this.prefix = prefix;
        }

        public String prefix() {
            return prefix;
        }
    }
}
