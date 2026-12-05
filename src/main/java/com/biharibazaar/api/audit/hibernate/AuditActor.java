package com.biharibazaar.api.audit.hibernate;

import com.biharibazaar.api.common.tracing.TraceContext;
import com.biharibazaar.api.common.web.ClientInfo;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The staff member behind the current request, with where the request came from.
 */
record AuditActor(String publicId, String roles, String method, String path, String ipAddress, String userAgent,
                  String traceId) {

    private static final int MAX_PATH_LENGTH = 255;

    /**
     * Empty for customers, anonymous callers and background jobs: only staff changes are audited.
     */
    static Optional<AuditActor> current() {
        Optional<String> publicId = CurrentUser.optionalPublicId();
        if (publicId.isEmpty()) {
            return Optional.empty();
        }
        Set<Role> staffRoles = CurrentUser.roles().stream().filter(Role.STAFF_ROLES::contains)
                .collect(Collectors.toSet());
        if (staffRoles.isEmpty()) {
            return Optional.empty();
        }
        String roles = staffRoles.stream().map(Role::name).sorted().collect(Collectors.joining(","));
        String traceId = MDC.get(TraceContext.MDC_TRACE_ID);
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            ClientInfo client = ClientInfo.from(request);
            String path = request.getRequestURI();
            return Optional.of(new AuditActor(publicId.get(), roles, request.getMethod(),
                    path == null || path.length() <= MAX_PATH_LENGTH ? path : path.substring(0, MAX_PATH_LENGTH),
                    client.ipAddress(), client.userAgent(), traceId));
        }
        return Optional.of(new AuditActor(publicId.get(), roles, null, null, null, null, traceId));
    }
}
