package com.farmshift.backendFarmShift.entity;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

/** A confirmed sales line. The parent order supplies the farming cycle. */
public record SalesOrderLine(
 Long flockId,
 @Size(max=200) String flockName,
 @Min(1) int quantity,
 @NotNull @DecimalMin("0.001") @Digits(integer=14, fraction=3) BigDecimal totalWeight,
 @NotNull @DecimalMin("0.01") @Digits(integer=14, fraction=2) BigDecimal unitPrice,
 @Min(0) Integer maleQuantity,
 @Min(0) Integer femaleQuantity,
 FlockGender gender) {
 public SalesOrderLine(Long flockId, String flockName, int quantity, BigDecimal totalWeight, BigDecimal unitPrice,
                       Integer maleQuantity, Integer femaleQuantity) {
  this(flockId, flockName, quantity, totalWeight, unitPrice, maleQuantity, femaleQuantity, null);
 }
 public BigDecimal totalAmount() { return totalWeight.multiply(unitPrice).setScale(2, java.math.RoundingMode.HALF_UP); }
}
