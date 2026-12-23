package com.biharibazaar.api.segment.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.segment.dto.SegmentCouponsRequest;
import com.biharibazaar.api.segment.dto.SegmentCustomerResponse;
import com.biharibazaar.api.segment.dto.SegmentPreviewResponse;
import com.biharibazaar.api.segment.dto.SegmentRequest;
import com.biharibazaar.api.segment.dto.SegmentResponse;
import com.biharibazaar.api.segment.service.SegmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "Admin: customer segments", description = "Groups of customers by rules (orders, spend, last order, "
        + "state, sign-up, marketing consent). Preview, list, export as CSV, and limit coupons to a segment. "
        + "Changes and export: ADMIN and SUPER_ADMIN; viewing: also SUPPORT.")
@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/segments")
@PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in"),
        @ApiResponse(responseCode = "403", description = "Wrong role")
})
public class AdminSegmentController {

    private final SegmentService service;

    @Operation(summary = "Segments", description = "With how many customers each has now")
    @ApiResponse(responseCode = "200", description = "By name")
    @GetMapping
    public List<SegmentResponse> list() {
        return service.list();
    }

    @Operation(summary = "Try rules without saving", description = "Count and up to 20 customers")
    @ApiResponse(responseCode = "200", description = "The preview")
    @PostMapping("/preview")
    public SegmentPreviewResponse preview(@Valid @RequestBody SegmentRequest request) {
        return service.preview(request);
    }

    @Operation(summary = "Create a segment")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "409", description = "Name taken")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public SegmentResponse create(@Valid @RequestBody SegmentRequest request) {
        return service.create(request);
    }

    @Operation(summary = "One segment")
    @ApiResponse(responseCode = "200", description = "The segment")
    @ApiResponse(responseCode = "404", description = "Not found")
    @GetMapping("/{segmentId}")
    public SegmentResponse get(@PathVariable String segmentId) {
        return service.get(segmentId);
    }

    @Operation(summary = "Change a segment", description = "Send every field")
    @ApiResponse(responseCode = "200", description = "Saved")
    @PutMapping("/{segmentId}")
    public SegmentResponse update(@PathVariable String segmentId, @Valid @RequestBody SegmentRequest request) {
        return service.update(segmentId, request);
    }

    @Operation(summary = "Delete a segment", description = "Its coupons then work for everyone again")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/{segmentId}")
    public void delete(@PathVariable String segmentId) {
        service.delete(segmentId);
    }

    @Operation(summary = "Customers in a segment")
    @ApiResponse(responseCode = "200", description = "A page of customers")
    @GetMapping("/{segmentId}/customers")
    public PageResponse<SegmentCustomerResponse> customers(@PathVariable String segmentId,
                                                           @RequestParam(defaultValue = "0") @Min(0) int page,
                                                           @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.customers(segmentId, page, size);
    }

    @Operation(summary = "Download the customers as CSV", description = "Contains customers' personal data: keep it "
            + "safe and email only those with marketingOptIn true")
    @ApiResponse(responseCode = "200", description = "text/csv")
    @GetMapping(value = "/{segmentId}/export", produces = "text/csv")
    public void export(@PathVariable String segmentId, HttpServletResponse response) throws IOException {
        response.setContentType("text/csv");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"segment-" + segmentId + ".csv\"");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        service.exportCsv(segmentId, response.getWriter());
    }

    @Operation(summary = "Limit coupons to this segment", description = "Replaces the list")
    @ApiResponse(responseCode = "200", description = "Saved")
    @ApiResponse(responseCode = "400", description = "Unknown coupon code")
    @PutMapping("/{segmentId}/coupons")
    public SegmentResponse coupons(@PathVariable String segmentId, @Valid @RequestBody SegmentCouponsRequest request) {
        return service.setCoupons(segmentId, request.couponCodes());
    }
}
