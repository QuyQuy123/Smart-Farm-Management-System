package com.farmshift.backendFarmShift.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record WarehouseOrderRequest(@NotEmpty List<@NotNull @Positive Long> warehouseIds) {}
