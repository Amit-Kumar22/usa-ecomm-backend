package com.biharibazaar.api.security;

import com.biharibazaar.api.common.error.ProblemDetailFactory;
import com.biharibazaar.api.common.error.ProblemResponseWriter;
import com.biharibazaar.api.config.AppProperties;
import com.biharibazaar.api.security.ratelimit.RateLimitFilter;
import com.biharibazaar.api.security.ratelimit.RateLimitProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        RateLimitProperties properties = new RateLimitProperties(true, 1000, List.of(
                new RateLimitProperties.Rule("login", List.of("POST"), List.of("/api/v1/auth/login"), 2, Duration.ofMinutes(1)),
                new RateLimitProperties.Rule("public", List.of(), List.of("/api/v1/public/**"), 1, Duration.ofMinutes(1))));
        AppProperties appProperties = new AppProperties(new AppProperties.Api("t", "1", "urn:problem-type:"),
                new AppProperties.Cors(List.of(), List.of(), List.of(), List.of(), 0), new AppProperties.Security(false));
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        filter = new RateLimitFilter(properties, new ProblemDetailFactory(appProperties, Clock.systemUTC()),
                new ProblemResponseWriter(mapper));
    }

    @Test
    void allowsUpToCapacityThenReturns429WithRetryAfter() throws Exception {
        assertThat(call("POST", "/api/v1/auth/login", "10.0.0.1").getStatus()).isEqualTo(200);
        MockHttpServletResponse second = call("POST", "/api/v1/auth/login", "10.0.0.1");
        assertThat(second.getStatus()).isEqualTo(200);
        assertThat(second.getHeader(RateLimitFilter.REMAINING_HEADER)).isEqualTo("0");

        MockHttpServletResponse third = call("POST", "/api/v1/auth/login", "10.0.0.1");
        assertThat(third.getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(third.getHeader("Retry-After"))).isBetween(1L, 60L);
        assertThat(third.getContentType()).isEqualTo("application/problem+json");
        assertThat(third.getContentAsString()).contains("\"errorCode\":\"TOO_MANY_REQUESTS\"");
    }

    @Test
    void bucketsArePerClientAndPerRule() throws Exception {
        call("POST", "/api/v1/auth/login", "10.0.0.2");
        call("POST", "/api/v1/auth/login", "10.0.0.2");
        assertThat(call("POST", "/api/v1/auth/login", "10.0.0.3").getStatus()).isEqualTo(200);
        assertThat(call("GET", "/api/v1/public/us-states", "10.0.0.2").getStatus()).isEqualTo(200);
    }

    @Test
    void requestsOutsideRulesAreNotLimited() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(call("GET", "/api/v1/me", "10.0.0.4").getStatus()).isEqualTo(200);
            assertThat(call("GET", "/api/v1/auth/login", "10.0.0.4").getStatus()).isEqualTo(200);
        }
    }

    private MockHttpServletResponse call(String method, String uri, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
