package com.biharibazaar.api.segment.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.pricing.service.CouponAudience;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.segment.domain.CustomerSegment;
import com.biharibazaar.api.segment.domain.SegmentRules;
import com.biharibazaar.api.segment.dto.SegmentCustomerResponse;
import com.biharibazaar.api.segment.dto.SegmentPreviewResponse;
import com.biharibazaar.api.segment.dto.SegmentRequest;
import com.biharibazaar.api.segment.dto.SegmentResponse;
import com.biharibazaar.api.segment.repository.CustomerSegmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Segment rules, members, CSV export and coupon targeting.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SegmentService implements CouponAudience {

    private static final int EXPORT_PAGE = 1000;

    private final CustomerSegmentRepository segments;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public List<SegmentResponse> list() {
        return segments.findAllByOrderByNameAsc().stream().map(this::view).toList();
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public SegmentResponse get(String segmentId) {
        return view(require(segmentId));
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public SegmentResponse create(SegmentRequest r) {
        String name = r.name().strip();
        if (segments.existsByNameIgnoreCase(name)) {
            throw new ConflictException(ErrorCode.CONFLICT, "A segment with this name already exists.");
        }
        CustomerSegment saved = segments.saveAndFlush(new CustomerSegment(name, blank(r.description()), rules(r)));
        log.info("Segment {} created by {}", saved.getPublicId(), CurrentUser.publicId());
        return view(saved);
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public SegmentResponse update(String segmentId, SegmentRequest r) {
        CustomerSegment segment = require(segmentId);
        String name = r.name().strip();
        if (!segment.getName().equalsIgnoreCase(name) && segments.existsByNameIgnoreCase(name)) {
            throw new ConflictException(ErrorCode.CONFLICT, "A segment with this name already exists.");
        }
        segment.update(name, blank(r.description()), rules(r));
        segments.flush();
        return view(segment);
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public void delete(String segmentId) {
        CustomerSegment segment = require(segmentId);
        jdbc.update("DELETE FROM segment_coupons WHERE segment_id = ?", segment.getId());
        segments.delete(segment);
        log.info("Segment {} deleted by {}", segmentId, CurrentUser.publicId());
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public SegmentPreviewResponse preview(SegmentRequest r) {
        SegmentQuery query = SegmentQuery.of(rules(r), Instant.now(clock));
        return new SegmentPreviewResponse(count(query), members(query, 20, 0));
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public PageResponse<SegmentCustomerResponse> customers(String segmentId, int page, int size) {
        SegmentQuery query = SegmentQuery.of(require(segmentId).rules(), Instant.now(clock));
        long total = count(query);
        return PageResponse.of(new PageImpl<>(members(query, size, (long) page * size), PageRequest.of(page, size), total),
                c -> c);
    }

    /** Writes the members as CSV. Customer data: admins only, and logged. */
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional(readOnly = true)
    public void exportCsv(String segmentId, Writer out) throws IOException {
        CustomerSegment segment = require(segmentId);
        SegmentQuery query = SegmentQuery.of(segment.rules(), Instant.now(clock));
        out.write("user_id,email,full_name,marketing_opt_in,paid_orders,spent_usd,last_order_at,joined_at\n");
        long offset = 0;
        int rows = 0;
        while (true) {
            List<SegmentCustomerResponse> page = members(query, EXPORT_PAGE, offset);
            for (SegmentCustomerResponse c : page) {
                out.write(String.join(",", csv(c.userId()), csv(c.email()), csv(c.fullName()),
                        String.valueOf(c.marketingOptIn()), String.valueOf(c.paidOrders()), c.spent().amount(),
                        c.lastOrderAt() == null ? "" : c.lastOrderAt().toString(), c.joinedAt().toString()));
                out.write("\n");
            }
            rows += page.size();
            if (page.size() < EXPORT_PAGE) {
                break;
            }
            offset += EXPORT_PAGE;
        }
        out.flush();
        log.info("Segment {} exported by {}: {} customers", segmentId, CurrentUser.publicId(), rows);
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public SegmentResponse setCoupons(String segmentId, List<String> codes) {
        CustomerSegment segment = require(segmentId);
        List<Long> couponIds = new ArrayList<>();
        for (String code : codes.stream().map(c -> c.strip().toUpperCase(Locale.ROOT)).distinct().toList()) {
            couponIds.add(jdbc.query("SELECT id FROM coupons WHERE code = ? AND deleted_at IS NULL",
                    (rs, i) -> rs.getLong(1), code).stream().findFirst().orElseThrow(() ->
                    ValidationException.ofField("couponCodes", "unknown coupon " + code, "Segment")));
        }
        jdbc.update("DELETE FROM segment_coupons WHERE segment_id = ?", segment.getId());
        couponIds.forEach(id -> jdbc.update("INSERT INTO segment_coupons (segment_id, coupon_id) VALUES (?, ?)",
                segment.getId(), id));
        log.info("Segment {} coupons set to {} by {}", segmentId, codes, CurrentUser.publicId());
        return view(segment);
    }

    /** Coupons linked to segments work only for members of at least one of them. */
    @Override
    public boolean allows(Long couponId, Long userId) {
        List<Long> linked = jdbc.queryForList("SELECT segment_id FROM segment_coupons WHERE coupon_id = ?", Long.class,
                couponId);
        if (linked.isEmpty()) {
            return true;
        }
        if (userId == null) {
            return false;
        }
        Instant now = Instant.now(clock);
        return segments.findAllById(linked).stream().anyMatch(segment -> {
            SegmentQuery query = SegmentQuery.of(segment.rules(), now);
            List<Object> args = new ArrayList<>(query.args);
            args.add(userId);
            Long found = jdbc.queryForObject(query.member(), Long.class, args.toArray());
            return found != null && found > 0;
        });
    }

    private long count(SegmentQuery query) {
        Long count = jdbc.queryForObject(query.count(), Long.class, query.args.toArray());
        return count == null ? 0 : count;
    }

    private List<SegmentCustomerResponse> members(SegmentQuery query, int limit, long offset) {
        return jdbc.query(query.page(limit, offset), SegmentService::customer, query.args.toArray());
    }

    private SegmentResponse view(CustomerSegment s) {
        SegmentRules r = s.rules();
        List<String> codes = jdbc.queryForList("""
                SELECT c.code FROM segment_coupons sc JOIN coupons c ON c.id = sc.coupon_id
                WHERE sc.segment_id = ? ORDER BY c.code""", String.class, s.getId());
        return new SegmentResponse(s.getPublicId(), s.getName(), s.getDescription(), r.minOrders(), r.maxOrders(),
                money(r.minSpendMinor()), money(r.maxSpendMinor()), r.orderedWithinDays(), r.notOrderedForDays(),
                r.joinedWithinDays(), r.states(), r.marketingOptIn(), count(SegmentQuery.of(r, Instant.now(clock))), codes,
                s.getCreatedAt(), s.getUpdatedAt());
    }

    private CustomerSegment require(String segmentId) {
        return segments.findByPublicId(segmentId).orElseThrow(() -> NotFoundException.of("Segment", segmentId));
    }

    private static SegmentRules rules(SegmentRequest r) {
        return new SegmentRules(r.minOrders(), r.maxOrders(), minor(r.minSpend()), minor(r.maxSpend()),
                r.orderedWithinDays(), r.notOrderedForDays(), r.joinedWithinDays(),
                r.states() == null ? List.of() : r.states().stream().map(s -> s.toUpperCase(Locale.ROOT)).distinct().toList(),
                r.marketingOptIn());
    }

    private static SegmentCustomerResponse customer(ResultSet rs, int i) throws SQLException {
        Timestamp last = rs.getTimestamp("last_order_at");
        return new SegmentCustomerResponse(rs.getString("public_id"), rs.getString("email"), rs.getString("full_name"),
                rs.getBoolean("marketing_opt_in"), rs.getLong("orders"),
                MoneyResponse.of(Money.ofMinor(rs.getLong("spend"), Currencies.SELLING)),
                last == null ? null : last.toInstant(), rs.getTimestamp("created_at").toInstant());
    }

    private static Long minor(BigDecimal amount) {
        return amount == null ? null : Money.ofMajor(amount, Currencies.SELLING).amountMinor();
    }

    private static MoneyResponse money(Long minor) {
        return minor == null ? null : MoneyResponse.of(Money.ofMinor(minor, Currencies.SELLING));
    }

    /** Quotes a cell, and stops spreadsheets from running it as a formula. */
    static String csv(String value) {
        if (value == null) {
            return "";
        }
        String safe = !value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
