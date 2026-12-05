package com.biharibazaar.api.audit.hibernate;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.audit.domain.AuditAction;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Hibernate;
import org.hibernate.collection.spi.PersistentCollection;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.event.spi.PostDeleteEvent;
import org.hibernate.event.spi.PostDeleteEventListener;
import org.hibernate.event.spi.PostInsertEvent;
import org.hibernate.event.spi.PostInsertEventListener;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.event.spi.PostUpdateEventListener;
import org.hibernate.event.spi.PreCollectionUpdateEvent;
import org.hibernate.event.spi.PreCollectionUpdateEventListener;
import org.hibernate.persister.entity.EntityPersister;
import org.hibernate.proxy.HibernateProxy;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAccessor;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Writes an audit row for each change a staff member makes to an {@link AuditTrail} entity. The row is
 * inserted on the same connection during the flush, so it commits or rolls back with the change.
 */
@Slf4j
@Component
public class AuditEventListener implements PostInsertEventListener, PostUpdateEventListener, PostDeleteEventListener,
        PreCollectionUpdateEventListener {

    static final String MASK = "***";
    private static final String SOFT_DELETE_FIELD = "deletedAt";
    private static final Set<String> BOOKKEEPING = Set.of("id", "publicId", "version", "createdAt", "updatedAt",
            "createdBy", "updatedBy");
    private static final Pattern SENSITIVE = Pattern.compile(
            "(?i).*(password|secret|token|hash|bank|account|ifsc|encrypted|otp|credential).*");
    private static final String INSERT = "INSERT INTO audit_logs (public_id, actor_public_id, actor_roles, action, "
            + "entity_type, entity_id, changes, request_method, request_path, ip_address, user_agent, trace_id, created_at) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private static final ClassValue<AuditTrail> TRAILS = new ClassValue<>() {
        @Override
        protected AuditTrail computeValue(Class<?> type) {
            return type.getAnnotation(AuditTrail.class);
        }
    };

    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AuditEventListener(ObjectMapper objectMapper, Clock clock) {
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public void onPostInsert(PostInsertEvent event) {
        AuditTrail trail = trail(event.getPersister());
        if (trail == null) {
            return;
        }
        Map<String, Object> changes = new LinkedHashMap<>();
        String[] names = event.getPersister().getPropertyNames();
        for (int i = 0; i < names.length; i++) {
            put(changes, trail, names[i], null, event.getState()[i]);
        }
        write(event.getSession(), AuditAction.CREATE, event.getPersister(), entityId(event.getEntity(), event.getId()),
                changes);
    }

    @Override
    public void onPostUpdate(PostUpdateEvent event) {
        AuditTrail trail = trail(event.getPersister());
        if (trail == null) {
            return;
        }
        String[] names = event.getPersister().getPropertyNames();
        Object[] before = event.getOldState();
        Object[] after = event.getState();
        Map<String, Object> changes = new LinkedHashMap<>();
        AuditAction action = AuditAction.UPDATE;
        for (int i = 0; i < names.length; i++) {
            Object old = before == null ? null : before[i];
            put(changes, trail, names[i], old, after[i]);
            if (SOFT_DELETE_FIELD.equals(names[i]) && old == null && after[i] != null) {
                action = AuditAction.DELETE;
            }
        }
        if (!changes.isEmpty()) {
            write(event.getSession(), action, event.getPersister(), entityId(event.getEntity(), event.getId()), changes);
        }
    }

    @Override
    public void onPostDelete(PostDeleteEvent event) {
        AuditTrail trail = trail(event.getPersister());
        if (trail == null) {
            return;
        }
        Map<String, Object> changes = new LinkedHashMap<>();
        String[] names = event.getPersister().getPropertyNames();
        for (int i = 0; i < names.length; i++) {
            put(changes, trail, names[i], event.getDeletedState()[i], null);
        }
        write(event.getSession(), AuditAction.DELETE, event.getPersister(), entityId(event.getEntity(), event.getId()),
                changes);
    }

    /**
     * Element collections, such as a user's roles. Runs before the rows change, while the old snapshot exists.
     */
    @Override
    public void onPreUpdateCollection(PreCollectionUpdateEvent event) {
        Object owner = event.getAffectedOwnerOrNull();
        if (owner == null || TRAILS.get(Hibernate.getClass(owner)) == null) {
            return;
        }
        PersistentCollection<?> collection = event.getCollection();
        String role = collection.getRole();
        String field = role == null ? "collection" : role.substring(role.lastIndexOf('.') + 1);
        Set<String> before = elements(collection.getStoredSnapshot());
        Set<String> after = elements(collection);
        if (before.equals(after)) {
            return;
        }
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(field, change(before, after));
        EntityPersister persister = event.getSession().getEntityPersister(null, owner);
        write(event.getSession(), AuditAction.UPDATE, persister, entityId(owner, event.getAffectedOwnerIdOrNull()),
                changes);
    }

    @Override
    public boolean requiresPostCommitHandling(EntityPersister persister) {
        return false;
    }

    private static AuditTrail trail(EntityPersister persister) {
        return TRAILS.get(persister.getMappedClass());
    }

    private void put(Map<String, Object> changes, AuditTrail trail, String name, Object before, Object after) {
        if (BOOKKEEPING.contains(name) || isCollection(before) || isCollection(after)) {
            return;
        }
        Object oldValue = simple(before);
        Object newValue = simple(after);
        if (Objects.equals(oldValue, newValue)) {
            return;
        }
        if (masked(trail, name)) {
            changes.put(name, change(oldValue == null ? null : MASK, newValue == null ? null : MASK));
        } else {
            changes.put(name, change(oldValue, newValue));
        }
    }

    private static Map<String, Object> change(Object before, Object after) {
        Map<String, Object> change = new LinkedHashMap<>();
        change.put("before", before);
        change.put("after", after);
        return change;
    }

    private static boolean masked(AuditTrail trail, String name) {
        if (SENSITIVE.matcher(name).matches()) {
            return true;
        }
        for (String field : trail.masked()) {
            if (field.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCollection(Object value) {
        return value instanceof Collection<?> || value instanceof Map<?, ?> || value instanceof PersistentCollection<?>;
    }

    private Object simple(Object value) {
        return switch (value) {
            case null -> null;
            case HibernateProxy proxy -> proxy.getHibernateLazyInitializer().getEntityName() + "#"
                    + proxy.getHibernateLazyInitializer().getInternalIdentifier();
            case BaseEntity entity -> entity.getPublicId();
            case Enum<?> constant -> constant.name();
            case BigDecimal decimal -> decimal.stripTrailingZeros().toPlainString();
            case Number number -> number;
            case Boolean bool -> bool;
            case CharSequence text -> text.toString();
            case TemporalAccessor time -> time.toString();
            case byte[] ignored -> "[binary]";
            default -> component(value);
        };
    }

    private Object component(Object value) {
        try {
            return objectMapper.convertValue(value, Object.class);
        } catch (IllegalArgumentException e) {
            return String.valueOf(value);
        }
    }

    private Set<String> elements(Object snapshot) {
        Collection<?> values = switch (snapshot) {
            case null -> List.of();
            case Map<?, ?> map -> map.values();
            case Collection<?> collection -> collection;
            default -> List.of(snapshot);
        };
        Set<String> result = new TreeSet<>();
        values.forEach(value -> result.add(String.valueOf(simple(value))));
        return result;
    }

    private static String entityId(Object entity, Object id) {
        if (entity instanceof BaseEntity base && base.getPublicId() != null) {
            return base.getPublicId();
        }
        return String.valueOf(id);
    }

    private void write(SharedSessionContractImplementor session, AuditAction action, EntityPersister persister,
                       String entityId, Map<String, Object> changes) {
        Optional<AuditActor> actor = AuditActor.current();
        if (actor.isEmpty()) {
            return;
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(changes);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Audit changes could not be written as JSON", e);
        }
        AuditActor who = actor.get();
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        String entityType = persister.getMappedClass().getSimpleName();
        session.doWork(connection -> {
            try (PreparedStatement insert = connection.prepareStatement(INSERT)) {
                insert.setString(1, UUID.randomUUID().toString());
                insert.setString(2, who.publicId());
                insert.setString(3, who.roles());
                insert.setString(4, action.name());
                insert.setString(5, entityType);
                insert.setString(6, entityId);
                insert.setString(7, json);
                insert.setString(8, who.method());
                insert.setString(9, who.path());
                insert.setString(10, who.ipAddress());
                insert.setString(11, who.userAgent());
                insert.setString(12, who.traceId());
                insert.setObject(13, now);
                insert.executeUpdate();
            }
        });
        log.debug("Audit {} {} {} by {}", action, entityType, entityId, who.publicId());
    }
}
