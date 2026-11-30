package com.biharibazaar.api.security;

import com.biharibazaar.api.auth.controller.AuthController;
import com.biharibazaar.api.cart.controller.CartController;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.config.AppProperties;
import com.biharibazaar.api.media.config.MediaProperties;
import com.biharibazaar.api.media.config.MediaStorageConfig;
import com.biharibazaar.api.payment.controller.PaymentWebhookController;
import com.biharibazaar.api.security.ratelimit.RateLimitFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.Arrays;

/**
 * Stateless JWT security.
 *
 * <ul>
 *     <li>Public: health probe, {@code /api/v1/public/**} and the credential endpoints in
 *     {@link AuthController#PUBLIC_PATHS} (a stale bearer token sent to them is ignored).</li>
 *     <li>{@code /api/v1/admin/**}: ADMIN, SUPER_ADMIN, SUPPORT (finer rules via {@code @PreAuthorize}).</li>
 *     <li>{@code /api/v1/warehouse/**}: WAREHOUSE_STAFF, ADMIN, SUPER_ADMIN.</li>
 *     <li>Every other {@code /api/v1/**}: any authenticated user.</li>
 *     <li>{@code GET /media/**}: public, only when media is stored on local disk (development).</li>
 *     <li>Everything else is denied.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String API_ONLY_CSP = "default-src 'none'; frame-ancestors 'none'";
    private static final String SWAGGER_UI_CSP =
            "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'";
    private static final String[] API_DOCS_PATHS = {"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"};

    private final AppProperties appProperties;
    private final MediaProperties mediaProperties;
    private final ProblemDetailSecurityHandler problemDetailSecurityHandler;
    private final Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        boolean publicApiDocs = appProperties.security().publicApiDocs();
        RequestMatcher publicAuthEndpoints = publicAuthEndpoints();
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .anonymous(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(publicApiDocs ? SWAGGER_UI_CSP : API_ONLY_CSP))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000)))
                .oauth2ResourceServer(oauth -> oauth
                        .bearerTokenResolver(bearerTokenResolver(publicAuthEndpoints))
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        .authenticationEntryPoint(problemDetailSecurityHandler)
                        .accessDeniedHandler(problemDetailSecurityHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(problemDetailSecurityHandler)
                        .accessDeniedHandler(problemDetailSecurityHandler))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(EndpointRequest.to(HealthEndpoint.class)).permitAll();
                    auth.requestMatchers(EndpointRequest.toAnyEndpoint())
                            .hasAnyRole(Role.ADMIN.name(), Role.SUPER_ADMIN.name());
                    if (publicApiDocs) {
                        auth.requestMatchers(API_DOCS_PATHS).permitAll();
                    } else {
                        auth.requestMatchers(API_DOCS_PATHS).hasAnyRole(Role.ADMIN.name(), Role.SUPER_ADMIN.name());
                    }
                    if (mediaProperties.storage() == MediaProperties.Storage.LOCAL) {
                        auth.requestMatchers(HttpMethod.GET, MediaStorageConfig.LOCAL_SERVE_PATH + "**").permitAll();
                    }
                    auth.requestMatchers(HttpMethod.OPTIONS, ApiPaths.V1 + "/**").permitAll();
                    auth.requestMatchers(publicAuthEndpoints).permitAll();
                    auth.requestMatchers(ApiPaths.PUBLIC + "/**").permitAll();
                    // Guests have carts too; method security protects /cart/merge.
                    auth.requestMatchers(CartController.BASE_PATH, CartController.BASE_PATH + "/**").permitAll();
                    // PayPal sends no token; each webhook is verified with PayPal instead.
                    auth.requestMatchers(HttpMethod.POST, PaymentWebhookController.PAYPAL_PATH).permitAll();
                    auth.requestMatchers(ApiPaths.ADMIN + "/**")
                            .hasAnyRole(Role.ADMIN.name(), Role.SUPER_ADMIN.name(), Role.SUPPORT.name());
                    auth.requestMatchers(ApiPaths.WAREHOUSE + "/**")
                            .hasAnyRole(Role.WAREHOUSE_STAFF.name(), Role.ADMIN.name(), Role.SUPER_ADMIN.name());
                    auth.requestMatchers(ApiPaths.V1 + "/**").authenticated();
                    auth.anyRequest().denyAll();
                });
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        AppProperties.Cors cors = appProperties.cors();
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(cors.allowedOrigins());
        configuration.setAllowedMethods(cors.allowedMethods());
        configuration.setAllowedHeaders(cors.allowedHeaders());
        configuration.setExposedHeaders(cors.exposedHeaders());
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(cors.maxAgeSeconds());
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        // "//api/..." is rejected as malformed; its error needs CORS headers too, or browsers hide it.
        source.registerCorsConfiguration("/api/**", configuration);
        source.registerCorsConfiguration("//api/**", configuration);
        return source;
    }

    /**
     * Applies CORS before the rate limiter and the security chain, so that their error responses (429,
     * rejected URLs) carry CORS headers as well. Without them a browser reports a CORS error instead of
     * the real one. The security chain applies the same rules again, which adds nothing.
     */
    @Bean
    public FilterRegistrationBean<CorsFilter> earlyCorsFilter(
            @Qualifier("corsConfigurationSource") CorsConfigurationSource corsConfigurationSource) {
        FilterRegistrationBean<CorsFilter> registration =
                new FilterRegistrationBean<>(new CorsFilter(corsConfigurationSource));
        registration.setOrder(RateLimitFilter.ORDER - 1);
        return registration;
    }

    private static RequestMatcher publicAuthEndpoints() {
        return new OrRequestMatcher(Arrays.stream(AuthController.PUBLIC_PATHS)
                .map(path -> (RequestMatcher) PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, path))
                .toList());
    }

    /**
     * Ignores the Authorization header on public credential endpoints, so an expired access token
     * left in a client cannot block login or refresh with a 401.
     */
    private static BearerTokenResolver bearerTokenResolver(RequestMatcher publicAuthEndpoints) {
        DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
        return request -> publicAuthEndpoints.matches(request) ? null : delegate.resolve(request);
    }
}
