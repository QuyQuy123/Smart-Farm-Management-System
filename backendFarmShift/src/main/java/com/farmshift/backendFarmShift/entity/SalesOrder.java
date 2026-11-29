package com.farmshift.backendFarmShift.entity;
import jakarta.persistence.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
@Entity @Table(name="sales_orders") @Data
public class SalesOrder {
 @Id private String id;
 @Column(nullable=false, unique=true) private String code;
 private LocalDate date;
 private String customer;
 private String phone;
 private String address;
 private String flock;
 private int quantity;
 @Column(name="flock_id") private Long flockId;
 @Column(name="male_quantity") private Integer maleQuantity;
 @Column(name="female_quantity") private Integer femaleQuantity;
 @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
 @Column(name="items", columnDefinition="jsonb")
 private java.util.List<SalesOrderLine> items;
 @Column(precision=19, scale=3) private BigDecimal totalWeight;
 private BigDecimal unitPrice;
 private BigDecimal totalAmount;
 private BigDecimal paidAmount;
 @Column(name="payment_method", length=100) private String paymentMethod;
 private String status;
 @Column(name="weight_slip_url", length=500) private String weightSlipUrl;
 @Column(columnDefinition="TEXT") private String note;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="customer_id") @com.fasterxml.jackson.annotation.JsonIgnore
 private CustomerContact buyer;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="cycle_id") @com.fasterxml.jackson.annotation.JsonIgnore
 private FarmingCycle cycle;
 @OneToOne(fetch=FetchType.LAZY) @JoinColumn(name="movement_id") @com.fasterxml.jackson.annotation.JsonIgnore
 private FlockMovement harvestMovement;
 @Column(name="created_at", updatable=false) private java.time.LocalDateTime createdAt;
 @PrePersist void recordCreationTime() { if(createdAt==null) createdAt=java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Bangkok")); }
 public Long getCycleId() { return cycle != null ? cycle.getId() : null; }
}
