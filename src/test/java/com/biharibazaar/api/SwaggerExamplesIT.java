package com.biharibazaar.api;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Swagger shows realistic samples: every plain field has an example, every endpoint documents its
 * success response, and errors are documented as the problem document the API really returns.
 */
class SwaggerExamplesIT extends AbstractIntegrationTest {

    private static final Set<String> METHODS = Set.of("get", "post", "put", "patch", "delete");

    private JsonNode doc;

    @BeforeEach
    void loadDocument() throws Exception {
        String token = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        var response = api.get("/v3/api-docs/all", token);
        assertThat(response.status()).as(response.raw()).isEqualTo(200);
        doc = response.json();
        Files.writeString(Path.of("target", "api-docs-all.json"), doc.toString());
    }

    @Test
    void everyPlainFieldHasAnExample() {
        List<String> missing = new ArrayList<>();
        int checked = 0;
        var schemas = doc.path("components").path("schemas");
        for (var schemaNames = schemas.fieldNames(); schemaNames.hasNext(); ) {
            String schemaName = schemaNames.next();
            var properties = schemas.path(schemaName).path("properties");
            for (var names = properties.fieldNames(); names.hasNext(); ) {
                String name = names.next();
                JsonNode property = properties.path(name);
                boolean array = "array".equals(property.path("type").asText());
                if (array && property.has("example")) {
                    checked++;
                    continue;
                }
                JsonNode target = array ? property.path("items") : property;
                if (target.has("$ref") || target.has("enum") || target.has("allOf") || target.has("properties")
                        || target.has("additionalProperties") || target.isMissingNode()
                        || Set.of("binary", "byte").contains(target.path("format").asText())
                        || Set.of("object", "").contains(target.path("type").asText())) {
                    continue;
                }
                checked++;
                if (!target.has("example")) {
                    missing.add(schemaName + "." + name);
                }
            }
        }
        assertThat(checked).isGreaterThan(500);
        assertThat(missing).as("Fields without an example").isEmpty();
    }

    @Test
    void everyEndpointDocumentsSuccessAndProblemResponses() {
        List<String> noSuccess = new ArrayList<>();
        List<String> wrongError = new ArrayList<>();
        var paths = doc.path("paths");
        for (var pathNames = paths.fieldNames(); pathNames.hasNext(); ) {
            String path = pathNames.next();
            for (var methods = paths.path(path).fieldNames(); methods.hasNext(); ) {
                String method = methods.next();
                if (!METHODS.contains(method)) {
                    continue;
                }
                var responses = paths.path(path).path(method).path("responses");
                boolean success = false;
                for (var codes = responses.fieldNames(); codes.hasNext(); ) {
                    String code = codes.next();
                    if (code.startsWith("2")) {
                        success = true;
                    } else if (code.startsWith("4") || code.startsWith("5")) {
                        JsonNode media = responses.path(code).path("content").path("application/problem+json");
                        if (!media.path("schema").path("$ref").asText().endsWith("/Problem")
                                || !media.path("example").has("errorCode")) {
                            wrongError.add(method + " " + path + " " + code);
                        }
                    }
                }
                if (!success) {
                    noSuccess.add(method + " " + path);
                }
            }
        }
        assertThat(noSuccess).as("Endpoints without a success response").isEmpty();
        assertThat(wrongError).as("Error responses not documented as a problem").isEmpty();
    }

    @Test
    void noEmptyDefaultsHideTheExamples() {
        String json = doc.toString();
        assertThat(json).doesNotContain("\"default\":null").doesNotContain("\"default\":\"\"");
    }

    @Test
    void samplesLookReal() {
        var schemas = doc.path("components").path("schemas");
        assertThat(schemas.path("Problem").path("properties").has("errorCode")).isTrue();
        var get = doc.path("paths").path("/api/v1/admin/catalog/products").path("get").path("responses");
        assertThat(get.path("200").path("content").path("application/json").path("schema").path("$ref").asText())
                .endsWith("PageResponseAdminProductSummary");
        assertThat(get.path("401").path("content").path("application/problem+json").path("example")
                .path("errorCode").asText()).isEqualTo("AUTHENTICATION_REQUIRED");
    }
}
