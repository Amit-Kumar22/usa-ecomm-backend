package com.biharibazaar.api;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Hidden;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guarantees that Swagger shows every endpoint the application serves: each {@code /api/v1} mapping
 * of every controller (except ones marked {@link Hidden}) must appear in the "all" OpenAPI group.
 */
class SwaggerCoverageIT extends AbstractIntegrationTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void everyApiEndpointIsDocumentedInTheAllGroup() throws Exception {
        String token = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        var response = api.get("/v3/api-docs/all", token);
        assertThat(response.status()).as(response.raw()).isEqualTo(200);
        JsonNode paths = response.json().path("paths");

        Set<String> documented = new TreeSet<>();
        paths.fieldNames().forEachRemaining(path -> paths.path(path).fieldNames()
                .forEachRemaining(method -> documented.add(method.toUpperCase(Locale.ROOT) + " " + path)));

        List<String> missing = new ArrayList<>();
        int served = 0;
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
            HandlerMethod handler = entry.getValue();
            if (!handler.getBeanType().getPackageName().startsWith("com.biharibazaar.api")
                    || handler.getBeanType().isAnnotationPresent(Hidden.class)
                    || handler.hasMethodAnnotation(Hidden.class)) {
                continue;
            }
            for (String path : entry.getKey().getPatternValues()) {
                if (!path.startsWith("/api/v1/")) {
                    continue;
                }
                for (RequestMethod method : entry.getKey().getMethodsCondition().getMethods()) {
                    served++;
                    String endpoint = method.name() + " " + path;
                    if (!documented.contains(endpoint)) {
                        missing.add(endpoint + " (" + handler.getBeanType().getSimpleName() + ")");
                    }
                }
            }
        }

        assertThat(served).isGreaterThan(80);
        assertThat(missing).as("Endpoints missing from Swagger").isEmpty();
        assertThat(documented).hasSize(served);
    }

    @Autowired
    private org.springframework.core.env.Environment environment;

    @Test
    void swaggerOpensTheAllGroupFirst() {
        assertThat(environment.getProperty("springdoc.swagger-ui.urls-primary-name")).isEqualTo("all");
    }
}
