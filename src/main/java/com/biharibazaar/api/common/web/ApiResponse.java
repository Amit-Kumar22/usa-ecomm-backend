package com.biharibazaar.api.common.web;

/**
 * Body for command endpoints that have no resource to return (e.g. "verification email sent").
 *
 * <p>Response conventions across the API:
 * <ul>
 *     <li>Single resource: the resource DTO itself (no wrapper).</li>
 *     <li>Collections: {@link PageResponse}.</li>
 *     <li>Commands without a resource: {@code ApiResponse}, or {@code 204 No Content}.</li>
 *     <li>Errors: RFC 7807 {@code application/problem+json}, see
 *     {@link com.biharibazaar.api.common.error.GlobalExceptionHandler}.</li>
 * </ul>
 */
public record ApiResponse(String message) {

    public static ApiResponse of(String message) {
        return new ApiResponse(message);
    }
}
