package com.biharibazaar.api.combo.controller;

import com.biharibazaar.api.combo.dto.ComboRequest;
import com.biharibazaar.api.combo.dto.ComboResponse;
import com.biharibazaar.api.combo.service.AdminComboService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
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

@Tag(name = "Admin: combos", description = "Buy-together deals. Roles: ADMIN, SUPER_ADMIN")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/combos")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminComboController {

    private final AdminComboService service;

    @Operation(summary = "Search combos", description = "Sort: name, sortOrder, createdAt, validTo")
    @ApiResponse(responseCode = "200", description = "Combos with today's prices")
    @GetMapping
    public PageResponse<ComboResponse> search(
            @Parameter(description = "Part of the name") @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean active,
            @ParameterObject @PageableDefault(size = 20, sort = "sortOrder", direction = Sort.Direction.ASC) Pageable pageable) {
        return service.search(q, active, pageable);
    }

    @Operation(summary = "Get a combo")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Combo"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @GetMapping("/{comboId}")
    public ComboResponse get(@PathVariable String comboId) {
        return service.get(comboId);
    }

    @Operation(summary = "Create a combo")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created"),
            @ApiResponse(responseCode = "400", description = "Validation failed (unknown variant, wrong discount fields)"),
            @ApiResponse(responseCode = "409", description = "Slug already used")
    })
    @PostMapping
    public ResponseEntity<ComboResponse> create(@Valid @RequestBody ComboRequest request) {
        ComboResponse created = service.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.comboId()).toUri()).body(created);
    }

    @Operation(summary = "Replace a combo", description = "Existing orders keep their discount.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "Slug already used")
    })
    @PutMapping("/{comboId}")
    public ComboResponse update(@PathVariable String comboId, @Valid @RequestBody ComboRequest request) {
        return service.update(comboId, request);
    }

    @Operation(summary = "Delete a combo", description = "Soft delete; it stops applying at once")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @DeleteMapping("/{comboId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String comboId) {
        service.delete(comboId);
    }
}
