package com.biharibazaar.api.config;

import com.biharibazaar.api.common.web.ApiPaths;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI document with a JWT bearer scheme and one group per API audience. Whether the docs are
 * served at all is controlled by {@code springdoc.api-docs.enabled} / {@code springdoc.swagger-ui.enabled}.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    public static final String BEARER_SCHEME = "bearerAuth";
    public static final String ALL_GROUP = "all";
    public static final String AUTH_GROUP = "auth";

    @Bean
    public OpenAPI apiDocument(AppProperties appProperties) {
        return new OpenAPI()
                .info(new Info()
                        .title(appProperties.api().title())
                        .version(appProperties.api().version())
                        .description("Cross-border D2C commerce API. Errors use RFC 7807 application/problem+json."))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }

    /**
     * Every API endpoint in one document; the group Swagger UI opens first. SwaggerCoverageIT fails the
     * build if any controller endpoint is missing from it.
     */
    @Bean
    public GroupedOpenApi allApi() {
        return GroupedOpenApi.builder()
                .group(ALL_GROUP)
                .pathsToMatch(ApiPaths.V1 + "/**")
                .build();
    }

    /**
     * Sign-up, login, tokens and passwords.
     */
    @Bean
    public GroupedOpenApi authApi() {
        return GroupedOpenApi.builder()
                .group(AUTH_GROUP)
                .pathsToMatch(ApiPaths.V1 + "/auth/**")
                .build();
    }

    @Bean
    public GroupedOpenApi publicApi() {
        return GroupedOpenApi.builder()
                .group("public")
                .pathsToMatch(ApiPaths.PUBLIC + "/**")
                .build();
    }

    @Bean
    public GroupedOpenApi customerApi() {
        return GroupedOpenApi.builder()
                .group("customer")
                .pathsToMatch(ApiPaths.V1 + "/**")
                .pathsToExclude(ApiPaths.V1 + "/auth/**", ApiPaths.PUBLIC + "/**", ApiPaths.ADMIN + "/**",
                        ApiPaths.WAREHOUSE + "/**")
                .build();
    }

    @Bean
    public GroupedOpenApi adminApi() {
        return GroupedOpenApi.builder()
                .group("admin")
                .pathsToMatch(ApiPaths.ADMIN + "/**")
                .build();
    }

    @Bean
    public GroupedOpenApi warehouseApi() {
        return GroupedOpenApi.builder()
                .group("warehouse")
                .pathsToMatch(ApiPaths.WAREHOUSE + "/**")
                .build();
    }
}
