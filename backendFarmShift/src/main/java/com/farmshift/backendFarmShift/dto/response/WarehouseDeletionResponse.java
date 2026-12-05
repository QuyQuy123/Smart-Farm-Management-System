package com.farmshift.backendFarmShift.dto.response;

public record WarehouseDeletionResponse(Long targetWarehouseId, String targetWarehouseName, int movedLots, boolean alreadyDeleted) {}
