package com.farmshift.backendFarmShift.dto.request;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import com.farmshift.backendFarmShift.entity.SalesOrderLine;
public record SalesOrderRequest(
 @NotBlank @Size(max=80) String id,
 @NotNull LocalDate date,
 @NotBlank @Size(max=200) String customer,
 @NotBlank @Pattern(regexp="[0-9]{10,11}") String phone,
 @NotBlank @Size(max=255) String address,
 @NotBlank @Size(max=255) String flock,
 @Min(1) int quantity,
 @NotNull @DecimalMin("0.001") BigDecimal totalWeight,
 @NotNull @DecimalMin("0.01") BigDecimal unitPrice,
 @NotBlank String status,
 BigDecimal paidAmount,
 @Size(max=5000) String note,
 @Size(max=50) String taxCode,
 @Size(max=100) String paymentMethod,
 @com.fasterxml.jackson.annotation.JsonAlias("batchId") Long cycleId,
 Long flockId,
 @Min(0) Integer maleQuantity,
 @Min(0) Integer femaleQuantity,
 @Size(min=1, max=100) java.util.List<@jakarta.validation.Valid @NotNull SalesOrderLine> items) {
 public SalesOrderRequest(String id, LocalDate date, String customer, String phone, String address, String flock,
                          int quantity, BigDecimal totalWeight, BigDecimal unitPrice, String status, BigDecimal paidAmount, String note,
                          String taxCode, String paymentMethod, Long cycleId, Long flockId, Integer maleQuantity, Integer femaleQuantity) {
  this(id,date,customer,phone,address,flock,quantity,totalWeight,unitPrice,status,paidAmount,note,taxCode,paymentMethod,cycleId,flockId,maleQuantity,femaleQuantity,null);
 }
 public SalesOrderRequest(String id, LocalDate date, String customer, String phone, String address, String flock,
                          int quantity, BigDecimal totalWeight, BigDecimal unitPrice, String status, BigDecimal paidAmount, String note,
                          String taxCode, String paymentMethod, Long cycleId, Long flockId) {
  this(id,date,customer,phone,address,flock,quantity,totalWeight,unitPrice,status,paidAmount,note,taxCode,paymentMethod,cycleId,flockId,null,null);
 }
 public SalesOrderRequest(String id, LocalDate date, String customer, String phone, String address, String flock,
                          int quantity, BigDecimal totalWeight, BigDecimal unitPrice, String status, BigDecimal paidAmount, String note,
                          String taxCode, String paymentMethod, Long cycleId) {
  this(id,date,customer,phone,address,flock,quantity,totalWeight,unitPrice,status,paidAmount,note,taxCode,paymentMethod,cycleId,null);
 }
 public SalesOrderRequest(String id, LocalDate date, String customer, String phone, String address, String flock,
                          int quantity, BigDecimal totalWeight, BigDecimal unitPrice, String status, BigDecimal paidAmount, String note) {
  this(id,date,customer,phone,address,flock,quantity,totalWeight,unitPrice,status,paidAmount,note,null,null,null);
 }
 public SalesOrderRequest(String id, LocalDate date, String customer, String phone, String address, String flock,
                          int quantity, BigDecimal totalWeight, BigDecimal unitPrice, String status, BigDecimal paidAmount, String note,
                          String taxCode, String paymentMethod) {
  this(id,date,customer,phone,address,flock,quantity,totalWeight,unitPrice,status,paidAmount,note,taxCode,paymentMethod,null);
 }
}
