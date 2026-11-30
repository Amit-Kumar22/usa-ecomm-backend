package com.biharibazaar.api.pricing.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.pricing.dto.CouponRequest;
import com.biharibazaar.api.pricing.dto.CouponResponse;
import com.biharibazaar.api.pricing.service.AdminCouponService;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Admin: coupons", description = "Roles: ADMIN, SUPER_ADMIN")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/coupons")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminCouponController {

    private final AdminCouponService service;

    @Operation(summary = "Search coupons", description = "Sort: code, createdAt, validFrom, validTo")
    @ApiResponse(responseCode = "200", description = "Coupons")
    @GetMapping
    public PageResponse<CouponResponse> search(
            @Parameter(description = "Part of the code") @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean active,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(q, active, pageable);
    }

    @Operation(summary = "Get a coupon")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Coupon"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @GetMapping("/{couponId}")
    public CouponResponse get(@PathVariable String couponId) {
        return service.get(couponId);
    }

    @Operation(summary = "Create a coupon")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "409", description = "COUPON_CODE_ALREADY_EXISTS (deleted codes stay reserved)")
    })
    @PostMapping
    public ResponseEntity<CouponResponse> create(@Valid @RequestBody CouponRequest request) {
        CouponResponse created = service.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.publicId()).toUri()).body(created);
    }

    @Operation(summary = "Replace a coupon's rules", description = "Existing orders keep their discount.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated"),
            @ApiResponse(responseCode = "400", description = "Validation failed, or the code was changed"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @PutMapping("/{couponId}")
    public CouponResponse update(@PathVariable String couponId, @Valid @RequestBody CouponRequest request) {
        return service.update(couponId, request);
    }

    @Operation(summary = "Delete a coupon", description = "Soft delete")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @DeleteMapping("/{couponId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String couponId) {
        service.delete(couponId);
    }
}
