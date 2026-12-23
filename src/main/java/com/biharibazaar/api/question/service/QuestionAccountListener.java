package com.biharibazaar.api.question.service;

import com.biharibazaar.api.user.domain.UserAccessRevokedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;

/**
 * A deleted account's open questions are removed. Answered ones stay, as "Customer", since the answer helps others.
 * Its helpful votes are removed and the counts taken again.
 */
@Component
@RequiredArgsConstructor
public class QuestionAccountListener {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    @EventListener
    public void onAccessRevoked(UserAccessRevokedEvent event) {
        if (event.cause() != UserAccessRevokedEvent.Cause.DELETED) {
            return;
        }
        Long userId = event.user().getId();
        jdbc.update("UPDATE product_questions SET deleted_at = ? WHERE user_id = ? AND status <> 'ANSWERED' "
                + "AND deleted_at IS NULL", Timestamp.from(Instant.now(clock)), userId);
        jdbc.update("UPDATE product_questions SET user_id = NULL, author_name = 'Customer' WHERE user_id = ?", userId);
        jdbc.update("""
                UPDATE product_reviews r JOIN review_helpful_votes v ON v.review_id = r.id AND v.user_id = ?
                SET r.helpful_count = r.helpful_count - 1""", userId);
        jdbc.update("DELETE FROM review_helpful_votes WHERE user_id = ?", userId);
    }
}
