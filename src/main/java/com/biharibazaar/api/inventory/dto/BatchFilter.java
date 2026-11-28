package com.biharibazaar.api.inventory.dto;

import com.biharibazaar.api.inventory.domain.BatchStatus;
import com.biharibazaar.api.inventory.domain.QcStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record BatchFilter(
        @Size(max = 40) String sku,
        QcStatus qcStatus,
        BatchStatus status,
        @Schema(description = "Only batches expiring on or before this date") LocalDate expiringBefore,
        @Schema(description = "Warehouse code") @Size(max = 32) String warehouse
) {
}
