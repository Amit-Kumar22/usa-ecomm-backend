package com.biharibazaar.api.common.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;

/**
 * Caller metadata recorded with sessions (refresh tokens) and security events. The IP address is the
 * client address after Nginx {@code X-Forwarded-For} processing.
 */
public record ClientInfo(String ipAddress, String userAgent, String guestCartToken) {

    private static final int MAX_USER_AGENT_LENGTH = 255;
    private static final int MAX_IP_LENGTH = 45;
    private static final int MAX_CART_TOKEN_LENGTH = 36;

    public static ClientInfo from(HttpServletRequest request) {
        return new ClientInfo(truncate(request.getRemoteAddr(), MAX_IP_LENGTH),
                truncate(request.getHeader(HttpHeaders.USER_AGENT), MAX_USER_AGENT_LENGTH),
                truncate(request.getHeader(HttpHeaderNames.CART_TOKEN), MAX_CART_TOKEN_LENGTH));
    }

    @Override
    public String toString() {
        return "ClientInfo[ipAddress=" + ipAddress + ", userAgent=" + userAgent + "]";
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
