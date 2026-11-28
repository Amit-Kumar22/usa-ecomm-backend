package com.biharibazaar.api.security;

import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.ProblemDetailFactory;
import com.biharibazaar.api.common.error.ProblemResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Writes 401/403 responses raised inside the security filter chain (missing or invalid bearer token,
 * insufficient role on a URL rule) in the same RFC 7807 format as
 * {@link com.biharibazaar.api.common.error.GlobalExceptionHandler}.
 */
@Component
@RequiredArgsConstructor
public class ProblemDetailSecurityHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ProblemDetailFactory problemFactory;
    private final ProblemResponseWriter responseWriter;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        boolean invalidToken = authException instanceof InvalidBearerTokenException;
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, invalidToken ? "Bearer error=\"invalid_token\"" : "Bearer");
        responseWriter.write(response, invalidToken
                ? problemFactory.create(ErrorCode.INVALID_TOKEN,
                "The access token is invalid or has expired.", request.getRequestURI())
                : problemFactory.create(ErrorCode.AUTHENTICATION_REQUIRED,
                "Full authentication is required to access this resource.", request.getRequestURI()));
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        responseWriter.write(response, problemFactory.create(ErrorCode.ACCESS_DENIED,
                "You do not have permission to perform this action.", request.getRequestURI()));
    }
}
