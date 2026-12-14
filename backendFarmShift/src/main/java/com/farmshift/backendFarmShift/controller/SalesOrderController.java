package com.farmshift.backendFarmShift.controller;
import com.farmshift.backendFarmShift.entity.SalesOrder;
import com.farmshift.backendFarmShift.dto.request.SalesOrderRequest;
import com.farmshift.backendFarmShift.dto.response.ApiResponse;
import com.farmshift.backendFarmShift.repository.SalesOrderRepository;
import com.farmshift.backendFarmShift.service.SalesOrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.List;
@RestController @RequestMapping("/api/sales/orders") @RequiredArgsConstructor
public class SalesOrderController {
 private final SalesOrderRepository orders;
 private final SalesOrderService service;
 private final com.farmshift.backendFarmShift.service.ocr.SalesWeightVisionClient weightVision;
 private final com.farmshift.backendFarmShift.service.ocr.WeightSlipStorage weightStorage;
 @PostMapping(value="/weight-slip/preview", consumes="multipart/form-data")
     @PreAuthorize("@rolePermissions.allowed(authentication, 'sales.ocr')")
 public ApiResponse<java.util.List<String>> previewWeightSlip(@RequestPart("file") org.springframework.web.multipart.MultipartFile file) {
  return ApiResponse.success("Bản xem trước phiếu cân", weightStorage.preview(file));
 }
 @PostMapping(value="/ocr", consumes="multipart/form-data")
     @PreAuthorize("@rolePermissions.allowed(authentication, 'sales.ocr')")
 public ApiResponse<com.fasterxml.jackson.databind.JsonNode> extractWeightSlip(@RequestPart("file") org.springframework.web.multipart.MultipartFile file) {
  return ApiResponse.success("Đã bóc tách phiếu cân. Vui lòng đối chiếu trước khi lưu.", weightVision.extract(weightStorage.validate(file)));
 }
 @PostMapping(value="/weight-slip", consumes="multipart/form-data")
     @PreAuthorize("@rolePermissions.allowed(authentication, 'sales.create')")
 public ApiResponse<SalesOrder> confirmWeightSlip(@Valid @RequestPart("data") SalesOrderRequest request,
      @RequestPart("file") org.springframework.web.multipart.MultipartFile file) {
  return ApiResponse.success("Đã lưu đơn bán và bản gốc phiếu cân", service.createWithWeightSlip(request, file));
 }

 private final com.farmshift.backendFarmShift.service.SalesInvoiceService invoiceService;
 @GetMapping("/{id}/invoice")
     @PreAuthorize("@rolePermissions.allowed(authentication, 'sales.view')")
 public ApiResponse<com.farmshift.backendFarmShift.dto.response.SalesInvoiceResponse> invoice(@PathVariable String id) {
  return ApiResponse.success("Thông tin hóa đơn bán hàng", invoiceService.get(id));
 }
 @GetMapping
     @PreAuthorize("@rolePermissions.allowed(authentication, 'sales.view')")
 public ApiResponse<List<SalesOrder>> list() {
  return ApiResponse.success("Danh sách đơn bán", orders.findAll(Sort.by("date").descending().and(Sort.by("id").descending())));
 }
 @PostMapping     @PreAuthorize("@rolePermissions.allowed(authentication, 'sales.create')")
 public ApiResponse<SalesOrder> create(@Valid @RequestBody SalesOrderRequest request) {
  return ApiResponse.success("Đã lưu đơn bán", service.create(request));
 }
 @PutMapping("/{id}")
     @PreAuthorize("@rolePermissions.allowed(authentication, 'sales.edit')")
 public ApiResponse<SalesOrder> update(@PathVariable String id, @Valid @RequestBody SalesOrderRequest request) {
  return ApiResponse.success("Đã cập nhật hóa đơn", service.update(id, request));
 }
 @PostMapping("/payments")
     @PreAuthorize("@rolePermissions.allowed(authentication, 'sales.pay')")
 public ApiResponse<List<SalesOrder>> pay(@Valid @RequestBody com.farmshift.backendFarmShift.dto.request.SalesPaymentRequest request) {
  return ApiResponse.success("Đã ghi nhận thanh toán", service.pay(request));
 }
}
