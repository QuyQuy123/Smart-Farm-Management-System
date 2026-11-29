package com.farmshift.backendFarmShift.dto.response;

import java.time.LocalDate;
import java.math.BigDecimal;

/** One incoming event; stock and editable catalog price do not replace documented receipt values. */
public record InventoryReceiptResponse(Long invoiceId, String invoiceCode, LocalDate importedDate,
                                       BigDecimal quantity, String unit, BigDecimal price,
                                       String sourceType, Long voucherId, String voucherCode,
                                       Long sourceInventoryItemId) {}
