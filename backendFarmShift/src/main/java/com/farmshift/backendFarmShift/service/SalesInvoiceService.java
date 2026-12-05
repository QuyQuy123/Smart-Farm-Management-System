package com.farmshift.backendFarmShift.service;
import com.farmshift.backendFarmShift.dto.response.SalesInvoiceResponse;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
@Service @RequiredArgsConstructor
public class SalesInvoiceService {
 private final SalesOrderRepository orders;
 private final CustomerContactRepository customers;
 @Value("${sales.invoice.seller.name:}") private String name;
 @Value("${sales.invoice.seller.tax-code:}") private String taxCode;
 @Value("${sales.invoice.seller.address:}") private String address;
 @Value("${sales.invoice.seller.phone:}") private String phone;
 @Value("${sales.invoice.seller.fax:}") private String fax;
 @Value("${sales.invoice.seller.bank-account:}") private String bankAccount;
 @Transactional(readOnly=true)
 public SalesInvoiceResponse get(String id) {
  var order=orders.findById(id).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn bán hàng."));
  var buyer=order.getBuyer();
  if(buyer==null) buyer=customers.findFirstByPhoneAndNameIgnoreCaseOrderByIdAsc(order.getPhone(),order.getCustomer()).orElse(null);
  var paid = order.getPaidAmount() == null ? java.math.BigDecimal.ZERO : order.getPaidAmount();
  var debt = order.getTotalAmount() == null ? null : order.getTotalAmount().subtract(paid).max(java.math.BigDecimal.ZERO);
  return new SalesInvoiceResponse(order.getCreatedAt()==null ? order.getDate() : order.getCreatedAt().toLocalDate(),
   new SalesInvoiceResponse.Seller(name,taxCode,address,phone,fax,bankAccount),
   new SalesInvoiceResponse.Buyer(buyer == null ? order.getCustomer() : buyer.getName(),
    buyer == null ? null : buyer.getTaxCode(), buyer == null ? order.getAddress() : buyer.getAddress(),
    order.getPaymentMethod() != null ? order.getPaymentMethod() : buyer == null ? null : buyer.getPaymentMethod()),
   new SalesInvoiceResponse.Order(order.getCode(),order.getQuantity(),order.getTotalWeight(),order.getUnitPrice(),order.getTotalAmount(),paid,debt,order.getNote(),order.getItems()));
 }
}
