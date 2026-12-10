package com.farmshift.backendFarmShift.service;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.dto.request.SalesOrderRequest;
import com.farmshift.backendFarmShift.dto.request.SalesPaymentRequest;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.ArrayList;

@Service
@Transactional(readOnly = true)
public class SalesOrderService {
 private final SalesOrderRepository orders;
 private final CustomerContactRepository customers;
 private final SalesInvoiceCodeService codes;
 private final com.farmshift.backendFarmShift.service.ocr.WeightSlipStorage weightSlipStorage;
 private final FarmingCycleRepository cycles;
 private final BarnRepository barns;
 private final FlockRepository flocks;
 private final FlockMovementRepository movements;
 @jakarta.persistence.PersistenceContext
 private jakarta.persistence.EntityManager entityManager;

 @Autowired
 public SalesOrderService(SalesOrderRepository orders, CustomerContactRepository customers,
                          SalesInvoiceCodeService codes,
                          com.farmshift.backendFarmShift.service.ocr.WeightSlipStorage weightSlipStorage,
                          FarmingCycleRepository cycles, BarnRepository barns,
                          FlockRepository flocks, FlockMovementRepository movements) {
  this.orders = orders;
  this.customers = customers;
  this.codes = codes;
  this.weightSlipStorage = weightSlipStorage;
  this.cycles = cycles;
  this.barns = barns;
  this.flocks = flocks;
  this.movements = movements;
 }

 public SalesOrderService(SalesOrderRepository orders, CustomerContactRepository customers,
                          SalesInvoiceCodeService codes,
                          com.farmshift.backendFarmShift.service.ocr.WeightSlipStorage weightSlipStorage) {
  this(orders, customers, codes, weightSlipStorage, null, null, null, null);
 }

 @Transactional
 @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'sales.create')")
    public SalesOrder createWithWeightSlip(SalesOrderRequest request, org.springframework.web.multipart.MultipartFile file) {
  var existing = orders.findById(request.id());
  if (existing.isPresent()) {
   if (existing.get().getWeightSlipUrl() == null) throw new BadRequestException("Mã đơn đã tồn tại. Vui lòng tạo đơn mới.");
   return existing.get();
  }
  if (request.cycleId() == null && request.flockId() == null) {
   throw new BadRequestException("Vui lòng chọn rõ lứa nuôi hoặc đàn xuất bán sau khi đối chiếu phiếu cân.", "MSG07");
  }
  if (effectiveLines(request).stream().anyMatch(line -> line.flockId() == null && line.gender() == null && (line.maleQuantity() == null || line.femaleQuantity() == null))) {
   throw new BadRequestException("Chưa xác định đủ số trống/mái. Vui lòng đối chiếu số con hoặc chọn rõ đàn xuất bán.", "MSG07");
  }
  weightSlipStorage.validate(file);
  var order = create(request);
  String url = weightSlipStorage.save(file);
  org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
   @Override public void afterCompletion(int status) {
    if (status != STATUS_COMMITTED) weightSlipStorage.delete(url);
   }
  });
  order.setWeightSlipUrl(url);
  return orders.save(order);
 }

 @Transactional
 @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'sales.create')")
    public SalesOrder create(SalesOrderRequest request) {
  var existing = orders.findById(request.id());
  if (existing.isPresent()) return existing.get();
  return save(new SalesOrder(), request);
 }

 @Transactional
 @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'sales.edit')")
    public SalesOrder update(String id, SalesOrderRequest request) {
  if (!id.equals(request.id())) throw new BadRequestException("Mã hóa đơn không khớp.");
  var order = orders.findForUpdate(id).orElseThrow(() -> new com.farmshift.backendFarmShift.exception.ResourceNotFoundException("Không tìm thấy hóa đơn."));
  return save(order, request);
 }

 @Transactional
 @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'sales.pay')")
    public List<SalesOrder> pay(SalesPaymentRequest request) {
  var invoices = orders.findByPhoneOrderByDateAscCreatedAtAscCodeAsc(request.phone().strip());
  var debt = invoices.stream().map(SalesOrderService::outstanding).reduce(BigDecimal.ZERO, BigDecimal::add);
  if (debt.compareTo(request.expectedDebt()) != 0) {
   throw new BadRequestException("Công nợ đã thay đổi. Vui lòng tải lại danh sách trước khi thanh toán.");
  }
  if (request.amount().compareTo(debt) > 0) {
   throw new BadRequestException("Số tiền thanh toán không được vượt quá công nợ.");
  }

  var remaining = request.amount();
  var updated = new ArrayList<SalesOrder>();
  for (var invoice : invoices) {
   if (remaining.signum() == 0) break;
   var due = outstanding(invoice);
   if (due.signum() == 0) continue;
   var allocated = due.min(remaining);
   invoice.setPaidAmount(invoice.getTotalAmount().subtract(due).add(allocated));
   invoice.setStatus(allocated.compareTo(due) == 0 ? "PAID" : "PARTIAL");
   invoice.setPaymentMethod(request.paymentMethod());
   var buyer = lockBuyer(invoice);
   if (buyer != null) {
    var buyerDebt = buyer.getDebt() == null ? BigDecimal.ZERO : buyer.getDebt();
    buyer.setDebt(buyerDebt.subtract(allocated).max(BigDecimal.ZERO));
   }
   updated.add(invoice);
   remaining = remaining.subtract(allocated);
  }
  return updated;
 }

 private static BigDecimal outstanding(SalesOrder order) {
  var paid = order.getPaidAmount() == null ? BigDecimal.ZERO : order.getPaidAmount();
  return order.getTotalAmount().subtract(paid).max(BigDecimal.ZERO);
 }

 private CustomerContact lockBuyer(SalesOrder order) {
  var buyer = order.getBuyer();
  return (buyer == null
   ? customers.findTopByPhoneAndNameIgnoreCaseOrderByIdAsc(order.getPhone(), order.getCustomer())
   : customers.findForUpdate(buyer.getId())).orElse(null);
 }

 private SalesOrder save(SalesOrder order, SalesOrderRequest request) {
  List<SalesOrderLine> lines = effectiveLines(request);
  if (lines.isEmpty() || lines.size() > 100) throw new BadRequestException("Đơn bán phải có từ 1 đến 100 dòng chi tiết.", "MSG07");
  long quantity = 0;
  BigDecimal weight = BigDecimal.ZERO, total = BigDecimal.ZERO;
  for (SalesOrderLine line : lines) {
   if (line == null || line.quantity() <= 0 || line.totalWeight() == null || line.totalWeight().signum() <= 0
     || line.unitPrice() == null || line.unitPrice().signum() <= 0) {
    throw new BadRequestException("Mỗi dòng phải có số con, khối lượng và đơn giá lớn hơn 0.", "MSG07");
   }
   if ((line.maleQuantity() != null || line.femaleQuantity() != null)
     && (line.maleQuantity() == null || line.femaleQuantity() == null || line.maleQuantity() < 0 || line.femaleQuantity() < 0
       || (long) line.maleQuantity() + line.femaleQuantity() != line.quantity())) {
    throw new BadRequestException("Vui lòng nhập đủ số trống và số mái không âm; tổng phải bằng số con xuất.", "MSG07");
   }
   quantity += line.quantity();
   weight = weight.add(line.totalWeight()); total = total.add(line.totalAmount());
  }
  if (quantity > Integer.MAX_VALUE) throw new BadRequestException("Tổng số con xuất vượt giới hạn cho phép.", "MSG07");
  boolean needsClassification = order.getWeightSlipUrl() != null || order.getMaleQuantity() != null
    || (order.getItems() != null && order.getItems().stream().anyMatch(line -> line.maleQuantity() != null || line.gender() != null));
  if (needsClassification && lines.stream().anyMatch(line -> line.flockId() == null && line.gender() == null && (line.maleQuantity() == null || line.femaleQuantity() == null))) {
   throw new BadRequestException("Vui lòng giữ đủ số trống/mái hoặc chọn rõ đàn xuất bán khi sửa đơn đã phân loại.", "MSG07");
  }
  if (request.items() != null) {
   if (request.cycleId() == null && request.flockId() == null) throw new BadRequestException("Vui lòng chọn lứa nuôi cho các dòng xuất bán.", "MSG07");
   boolean completeGender = lines.stream().allMatch(line -> line.maleQuantity() != null && line.femaleQuantity() != null);
   request = new SalesOrderRequest(request.id(), request.date(), request.customer(), request.phone(), request.address(), request.flock(),
     (int) quantity, weight, total.divide(weight, 2, RoundingMode.HALF_UP), request.status(), request.paidAmount(), request.note(),
     request.taxCode(), request.paymentMethod(), request.cycleId(), lines.size() == 1 ? lines.get(0).flockId() : null,
     completeGender ? lines.stream().mapToInt(SalesOrderLine::maleQuantity).sum() : null,
     completeGender ? lines.stream().mapToInt(SalesOrderLine::femaleQuantity).sum() : null, lines);
  }
  if (request.maleQuantity() != null || request.femaleQuantity() != null) {
   if (request.cycleId() == null && request.flockId() == null) {
    throw new BadRequestException("Vui lòng chọn rõ lứa nuôi hoặc đàn khi xuất theo số trống/mái.", "MSG07");
   }
   if (request.maleQuantity() == null || request.femaleQuantity() == null
     || request.maleQuantity() < 0 || request.femaleQuantity() < 0
     || (long) request.maleQuantity() + request.femaleQuantity() != request.quantity()) {
    throw new BadRequestException("Vui lòng nhập đủ số trống và số mái không âm; tổng phải bằng số con xuất.", "MSG07");
   }
  }
  BigDecimal paid = switch (request.status()) {
   case "PAID" -> total;
   case "DEBT" -> BigDecimal.ZERO;
   case "PARTIAL" -> {
    if (request.paidAmount() == null || request.paidAmount().signum() <= 0 || request.paidAmount().compareTo(total) >= 0)
     throw new BadRequestException("Số tiền đã trả phải lớn hơn 0 và nhỏ hơn tổng doanh thu.");
    yield request.paidAmount().setScale(2, RoundingMode.HALF_UP);
   }
   default -> throw new BadRequestException("Trạng thái thanh toán không hợp lệ.");
  };

  if (order.getId() != null) {
   var previousBuyer = lockBuyer(order);
   if (previousBuyer != null) {
    previousBuyer.setTotalBought((previousBuyer.getTotalBought() == null ? BigDecimal.ZERO : previousBuyer.getTotalBought()).subtract(order.getTotalAmount()));
    previousBuyer.setDebt((previousBuyer.getDebt() == null ? BigDecimal.ZERO : previousBuyer.getDebt()).subtract(order.getTotalAmount().subtract(order.getPaidAmount())));
    customers.save(previousBuyer);
   }
   revertPreviousHarvest(order);
  }

  var customer = customers.findTopByPhoneAndNameIgnoreCaseOrderByIdAsc(request.phone().strip(), request.customer().strip())
    .map(found -> found.getId() != null ? customers.findForUpdate(found.getId()).orElse(found) : found)
    .orElseGet(CustomerContact::new);
  customer.setName(request.customer().strip()); customer.setPhone(request.phone().strip()); customer.setAddress(request.address().strip());
  if(request.taxCode()!=null && !request.taxCode().isBlank()) customer.setTaxCode(request.taxCode().strip());
  if(request.paymentMethod()!=null && !request.paymentMethod().isBlank()) customer.setPaymentMethod(request.paymentMethod().strip());
  customer.setTotalBought((customer.getTotalBought() == null ? BigDecimal.ZERO : customer.getTotalBought()).add(total));
  customer.setDebt((customer.getDebt() == null ? BigDecimal.ZERO : customer.getDebt()).add(total.subtract(paid)));
  customers.save(customer);

  order.setBuyer(customer);
  if (order.getId() == null) { order.setId(request.id()); order.setCode(codes.nextCode()); }
  order.setDate(request.date()); order.setCustomer(customer.getName()); order.setPhone(customer.getPhone()); order.setAddress(customer.getAddress());
  order.setFlock(request.flock()); order.setQuantity(request.quantity()); order.setTotalWeight(request.totalWeight()); order.setUnitPrice(request.unitPrice());
  order.setTotalAmount(total); order.setPaidAmount(paid); order.setStatus(request.status()); order.setNote(request.note());
  order.setPaymentMethod(request.paymentMethod());

  order.setFlockId(request.flockId());
  order.setMaleQuantity(request.maleQuantity());
  order.setFemaleQuantity(request.femaleQuantity());
  order.setItems(request.items() == null ? null : List.copyOf(lines));
  FarmingCycle cycle = resolveCycle(request);
  if (cycle == null && request.maleQuantity() != null) {
   throw new BadRequestException("Vui lòng chọn lứa nuôi hoặc đàn cụ thể để xuất bán theo số trống/mái.", "MSG07");
  }
  if (cycle != null) {
   applyHarvest(order, request, cycle, lines);
  } else if (order.getHarvestMovement() != null) {
   FlockMovement orphanedMovement = order.getHarvestMovement();
   order.setHarvestMovement(null);
   order.setCycle(null);
   if (movements != null) {
    movements.delete(orphanedMovement);
   }
  }

  return orders.save(order);
 }

 private static List<SalesOrderLine> effectiveLines(SalesOrderRequest request) {
  List<SalesOrderLine> lines = request.items() != null ? request.items() : List.of(new SalesOrderLine(request.flockId(), null,
    request.quantity(), request.totalWeight(), request.unitPrice(), request.maleQuantity(), request.femaleQuantity()));
  return lines.stream().map(line -> {
   if ((line.gender() == FlockGender.MALE || line.gender() == FlockGender.FEMALE)
     && line.maleQuantity() == null && line.femaleQuantity() == null) {
    return new SalesOrderLine(line.flockId(), line.flockName(), line.quantity(), line.totalWeight(), line.unitPrice(),
      line.gender() == FlockGender.MALE ? line.quantity() : 0, line.gender() == FlockGender.FEMALE ? line.quantity() : 0, line.gender());
   }
   return line;
  }).toList();
 }

 private void refreshManaged(Object value) {
  if (entityManager != null && entityManager.contains(value)) entityManager.refresh(value);
 }

 private void revertPreviousHarvest(SalesOrder order) {
  if (movements == null) return;
  List<FlockMovement> allocations = movements.findAllBySalesOrderIdOrderByIdAsc(order.getId());
  if (allocations.isEmpty() && order.getHarvestMovement() != null) allocations = List.of(order.getHarvestMovement());
  if (allocations.isEmpty()) return;
  FarmingCycle cycle = allocations.get(0).getFlock().getCycle();
  Barn barn = barns.findByIdForUpdate(cycle.getBarn().getId()).orElseThrow();
  refreshManaged(barn);
  refreshManaged(cycle);
  if (cycle.getStatus() == CycleStatus.CLOSED && cycles.findFirstByBarnIdAndStatus(barn.getId(), CycleStatus.ACTIVE)
    .filter(active -> !active.getId().equals(cycle.getId())).isPresent()) {
   throw new BadRequestException("Không thể sửa xuất bán của lứa đã kết thúc khi chuồng đã mở lứa mới (MSG39).");
  }
  List<Flock> locked = flocks.findAllByCycleIdForUpdate(cycle.getId());
  java.util.Map<Long, Flock> byId = new java.util.HashMap<>();
  for (Flock flock : locked) { refreshManaged(flock); byId.put(flock.getId(), flock); }
  int returned = 0;
  for (FlockMovement allocation : allocations) {
   Flock flock = byId.get(allocation.getFlock().getId());
   if (flock == null) throw new BadRequestException("Không tìm thấy đàn của đơn bán (MSG27).");
   flock.setQuantity(flock.getQuantity() + allocation.getQuantity());
   flock.setStatus(FlockStatus.ACTIVE);
   flocks.save(flock);
   returned += allocation.getQuantity();
  }
  barn.setCurrentQuantity(barn.getCurrentQuantity() + returned);
  barn.setStatus(BarnStatus.ACTIVE);
  barns.save(barn);
  refreshManaged(cycle);
  if (cycle.getStatus() == CycleStatus.CLOSED) {
   cycle.setStatus(CycleStatus.ACTIVE);
   cycle.setEndDate(null);
   cycles.save(cycle);
  }
  order.setHarvestMovement(null);
  order.setCycle(null);
  if (entityManager != null) entityManager.flush();
  movements.deleteAll(allocations);
  if (entityManager != null) entityManager.flush();
 }

 private record HarvestAllocation(Flock flock, int quantity, BigDecimal weight, BigDecimal price) {}

 private void applyHarvest(SalesOrder order, SalesOrderRequest request, FarmingCycle cycle, List<SalesOrderLine> lines) {
  Barn barn = barns.findByIdForUpdate(cycle.getBarn().getId()).orElseThrow();
  refreshManaged(barn);
  refreshManaged(cycle);
  List<Flock> cycleFlocks = flocks.findAllByCycleIdForUpdate(cycle.getId());
  for (Flock flock : cycleFlocks) refreshManaged(flock);
  if (cycle.getStatus() == CycleStatus.CLOSED) throw new BadRequestException("Lứa nuôi đã kết thúc (MSG39).");
  java.util.Map<Long, Integer> stock = new java.util.HashMap<>();
  for (Flock flock : cycleFlocks) stock.put(flock.getId(), flock.getStatus() == FlockStatus.ACTIVE ? flock.getQuantity() : 0);
  List<HarvestAllocation> plan = new ArrayList<>();
  List<SalesOrderLine> confirmedLines = new ArrayList<>();
  for (int index = 0; index < lines.size(); index++) {
   SalesOrderLine line = lines.get(index);
   String prefix = lines.size() > 1 ? "Dòng " + (index + 1) + ": " : "";
   if (line.flockId() != null && !stock.containsKey(line.flockId())) {
    throw new BadRequestException(prefix + "Đàn được chọn không thuộc lứa nuôi.", "MSG27");
   }
   if (line.gender() != null && ((line.gender() == FlockGender.MALE && line.femaleQuantity() != null && line.femaleQuantity() > 0)
     || (line.gender() == FlockGender.FEMALE && line.maleQuantity() != null && line.maleQuantity() > 0)
     || (line.gender() == FlockGender.MIXED && (line.maleQuantity() != null || line.femaleQuantity() != null)))) {
    throw new BadRequestException(prefix + "Số trống/mái không phù hợp với nhóm xuất bán đã chọn.", "MSG07");
   }
   if (request.items() != null && line.flockId() == null && line.gender() == null && line.maleQuantity() == null
     && cycleFlocks.stream().filter(f -> stock.get(f.getId()) > 0).map(Flock::getGender).distinct().count() > 1) {
    throw new BadRequestException(prefix + "Lứa có nhiều loại đàn. Vui lòng chọn rõ Trống, Mái hoặc Xô.", "MSG07");
   }
   List<Flock> targets = cycleFlocks.stream().filter(f -> stock.get(f.getId()) > 0)
     .filter(f -> line.flockId() == null || line.flockId().equals(f.getId()))
     .filter(f -> line.gender() == null || line.gender() == f.getGender()).toList();
   long available = targets.stream().mapToLong(f -> stock.get(f.getId())).sum();
   if (line.quantity() > available) {
    throw new BadRequestException(prefix + "Số lượng xuất bán (" + line.quantity() + ") vượt quá số lượng tồn hiện tại của "
      + (line.flockId() == null ? "lứa" : "đàn") + " (" + available + " con). Vui lòng kiểm tra lại số dư tồn.", "MSG27");
   }
   boolean genderAllocation = line.maleQuantity() != null;
   if (genderAllocation && line.flockId() == null) {
    long maleStock = targets.stream().filter(f -> f.getGender() == FlockGender.MALE).mapToLong(f -> stock.get(f.getId())).sum();
    long femaleStock = targets.stream().filter(f -> f.getGender() == FlockGender.FEMALE).mapToLong(f -> stock.get(f.getId())).sum();
    if (line.maleQuantity() > maleStock || line.femaleQuantity() > femaleStock) {
     throw new BadRequestException(prefix + "Không đủ tồn theo phân loại: cần " + line.maleQuantity() + " con trống và "
       + line.femaleQuantity() + " con mái; hiện còn " + maleStock + " con trống và " + femaleStock
       + " con mái. Vui lòng đối chiếu số liệu hoặc chọn rõ đàn xuất bán; hệ thống không tự lấy từ đàn xô.", "MSG27");
    }
   } else if (genderAllocation && !targets.isEmpty()) {
    FlockGender gender = targets.get(0).getGender();
    if ((gender == FlockGender.MALE && line.femaleQuantity() > 0) || (gender == FlockGender.FEMALE && line.maleQuantity() > 0)) {
     throw new BadRequestException(prefix + "Số trống/mái không phù hợp với đàn đã chọn. Vui lòng chọn lại đàn hoặc sửa số con theo phiếu.", "MSG07");
    }
   }
   int remaining = line.quantity();
   int remainingMales = genderAllocation ? line.maleQuantity() : 0;
   int remainingFemales = genderAllocation ? line.femaleQuantity() : 0;
   BigDecimal remainingWeight = line.totalWeight();
   for (Flock flock : targets) {
    if (remaining == 0) break;
    int wanted = remaining;
    if (genderAllocation && line.flockId() == null) {
     wanted = flock.getGender() == FlockGender.MALE ? remainingMales : flock.getGender() == FlockGender.FEMALE ? remainingFemales : 0;
    }
    int taken = Math.min(wanted, stock.get(flock.getId()));
    if (taken == 0) continue;
    BigDecimal allocatedWeight = taken == remaining ? remainingWeight : line.totalWeight().multiply(BigDecimal.valueOf(taken))
      .divide(BigDecimal.valueOf(line.quantity()), request.items() == null ? 2 : 3, RoundingMode.HALF_UP).min(remainingWeight);
    plan.add(new HarvestAllocation(flock, taken, allocatedWeight, line.unitPrice()));
    stock.put(flock.getId(), stock.get(flock.getId()) - taken);
    remaining -= taken;
    if (flock.getGender() == FlockGender.MALE) remainingMales -= taken;
    if (flock.getGender() == FlockGender.FEMALE) remainingFemales -= taken;
    remainingWeight = remainingWeight.subtract(allocatedWeight);
   }
   if (remaining != 0) throw new BadRequestException(prefix + "Không đủ tồn theo nhóm xuất bán đã chọn.", "MSG27");
   String groupName = line.gender() == FlockGender.MALE ? "Trống" : line.gender() == FlockGender.FEMALE ? "Mái"
     : line.gender() == FlockGender.MIXED ? "Xô" : "Cả lứa";
   String name = line.flockId() == null ? groupName : targets.get(0).getName();
   confirmedLines.add(new SalesOrderLine(line.flockId(), name, line.quantity(), line.totalWeight(), line.unitPrice(), line.maleQuantity(), line.femaleQuantity(), line.gender()));
  }
  // The entire plan is validated against cumulative stock before changing any flock.
  for (HarvestAllocation allocation : plan) {
   Flock flock = allocation.flock();
   flock.setQuantity(flock.getQuantity() - allocation.quantity());
   if (flock.getQuantity() == 0) flock.setStatus(FlockStatus.ARCHIVED);
   flocks.save(flock);
   FlockMovement movement = new FlockMovement();
   movement.setSalesOrderId(order.getId()); movement.setFlock(flock); movement.setType(FlockMovementType.HARVEST);
   movement.setMovementDate(order.getDate()); movement.setQuantity(allocation.quantity());
   movement.setWeightKg(allocation.weight()); movement.setUnitPrice(allocation.price());
   movement.setNote("Đơn bán " + (order.getCode() != null ? order.getCode() : "")
     + (order.getNote() != null && !order.getNote().isBlank() ? " - " + order.getNote().strip() : ""));
   movement.setCreatedBy("Bán hàng"); movement = movements.save(movement);
   if (order.getHarvestMovement() == null) order.setHarvestMovement(movement);
  }
  if (request.items() != null) order.setItems(confirmedLines);
  barn.setCurrentQuantity(Math.max(0, barn.getCurrentQuantity() - order.getQuantity()));
  barns.save(barn);
  if (cycleFlocks.stream().mapToLong(Flock::getQuantity).sum() == 0) {
   barn.setStatus(BarnStatus.INACTIVE);
   cycle.setStatus(CycleStatus.CLOSED);
   cycle.setEndDate(order.getDate());
   cycles.save(cycle);
  }
  order.setCycle(cycle);
  order.setFlockId(request.flockId());
 }

 private FarmingCycle resolveCycle(SalesOrderRequest request) {
  if (cycles == null) return null;
  if (request.cycleId() != null) {
   var c = cycles.findById(request.cycleId());
   if (c.isPresent()) return c.get();
   throw new BadRequestException("Không tìm thấy lứa nuôi (MSG27).");
  }
  if (request.flockId() != null) {
   return flocks.findById(request.flockId()).map(Flock::getCycle)
     .orElseThrow(() -> new BadRequestException("Không tìm thấy đàn (MSG27)."));
  }
  String flockStr = request.flock();
  if (flockStr == null || flockStr.isBlank()) return null;
  flockStr = flockStr.trim();
  if (flockStr.matches("^\\d+$")) {
   try {
    Long id = Long.parseLong(flockStr);
    var c = cycles.findById(id);
    if (c.isPresent()) return c.get();
   } catch (Exception ignored) {}
  }
  var matcher = java.util.regex.Pattern.compile("L(\\d+)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(flockStr);
  if (matcher.find()) {
   try {
    Long id = Long.parseLong(matcher.group(1));
    var c = cycles.findById(id);
    if (c.isPresent()) return c.get();
   } catch (Exception ignored) {}
  }
  List<FarmingCycle> all = cycles.findAllWithBarnAndAreaForReport();
  if (all == null || all.isEmpty()) {
   all = cycles.findAll();
  }
  for (FarmingCycle c : all) {
   String code = String.format(java.util.Locale.ROOT, "L%06d", c.getId());
   if (flockStr.contains(code)) return c;
   if (c.getBarn() != null) {
    String barnName = c.getBarn().getName();
    String areaName = c.getBarn().getArea() != null ? c.getBarn().getArea().getName() : "";
    if (!barnName.isBlank() && flockStr.contains(barnName)) {
     if (areaName.isBlank() || flockStr.contains(areaName)) {
      return c;
     }
    }
   }
  }
  return null;
 }
}
