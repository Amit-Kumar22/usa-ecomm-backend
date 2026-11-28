package com.biharibazaar.api.common.web;

/**
 * URL prefixes for each API audience. Controllers must build their mappings from these constants so
 * that security rules and OpenAPI groups stay aligned.
 */
public final class ApiPaths {

    public static final String V1 = "/api/v1";
    public static final String PUBLIC = V1 + "/public";
    public static final String ADMIN = V1 + "/admin";
    public static final String WAREHOUSE = V1 + "/warehouse";

    private ApiPaths() {
    }
}
