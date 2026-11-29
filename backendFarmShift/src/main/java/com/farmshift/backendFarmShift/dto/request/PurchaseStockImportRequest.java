package com.farmshift.backendFarmShift.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record PurchaseStockImportRequest(@NotEmpty List<@NotNull @Valid Destination> items) {
    public record Destination(@NotNull @Positive Long itemId, @Positive Long warehouseId) {}
}
