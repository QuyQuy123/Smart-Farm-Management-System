package com.farmshift.backendFarmShift;
import com.farmshift.backendFarmShift.service.SalesOrderService;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.dto.request.SalesOrderRequest;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class SalesOrderServiceTest {
 private static class HarvestFixture {
  final SalesOrderRepository orders = mock(SalesOrderRepository.class);
  final CustomerContactRepository customers = mock(CustomerContactRepository.class);
  final FarmingCycleRepository cycles = mock(FarmingCycleRepository.class);
  final BarnRepository barns = mock(BarnRepository.class);
  final FlockRepository flocks = mock(FlockRepository.class);
  final FlockMovementRepository movements = mock(FlockMovementRepository.class);
  final Barn barn = new Barn();
  final FarmingCycle cycle = new FarmingCycle();
  final List<FlockMovement> saved = new java.util.ArrayList<>();
  final List<Flock> birds = new java.util.ArrayList<>();
  final SalesOrderService service;
  HarvestFixture() {
   barn.setId(10L); barn.setCurrentQuantity(3000);
   cycle.setId(1L); cycle.setBarn(barn); cycle.setStatus(CycleStatus.ACTIVE);
   for (int quantity : new int[]{1223, 1231, 546}) {
    Flock flock = new Flock(); flock.setId((long) birds.size() + 1); flock.setCycle(cycle);
    flock.setQuantity(quantity); flock.setStatus(FlockStatus.ACTIVE); birds.add(flock);
    flock.setGender(new FlockGender[]{FlockGender.MALE, FlockGender.FEMALE, FlockGender.MIXED}[birds.size() - 1]);
   }
   when(orders.save(any())).thenAnswer(call -> call.getArgument(0));
   when(cycles.findById(1L)).thenReturn(Optional.of(cycle));
   when(barns.findByIdForUpdate(10L)).thenReturn(Optional.of(barn));
   when(flocks.findAllByCycleIdForUpdate(1L)).thenReturn(birds);
   when(movements.save(any())).thenAnswer(call -> { FlockMovement m = call.getArgument(0); saved.add(m); return m; });
   service = new SalesOrderService(orders, customers,
    mock(com.farmshift.backendFarmShift.service.SalesInvoiceCodeService.class),
    mock(com.farmshift.backendFarmShift.service.ocr.WeightSlipStorage.class), cycles, barns, flocks, movements);
  }
  SalesOrderRequest request(int quantity, Long flockId) {
   return new SalesOrderRequest("multi", LocalDate.now(com.farmshift.backendFarmShift.service.CycleService.VN_ZONE),
    "Buyer", "0912345678", "Address", "L000001", quantity, new BigDecimal("5364.17"),
    new BigDecimal("75000"), "PAID", null, null, null, null, 1L, flockId);
  }
  SalesOrderRequest request(int quantity, Long flockId, Integer males, Integer females) {
   var r = request(quantity, flockId);
   return new SalesOrderRequest(r.id(), r.date(), r.customer(), r.phone(), r.address(), r.flock(), r.quantity(),
    r.totalWeight(), r.unitPrice(), r.status(), r.paidAmount(), r.note(), r.taxCode(), r.paymentMethod(), r.cycleId(), r.flockId(), males, females);
  }
  SalesOrderRequest lines(SalesOrderLine... lines) {
   var r = request(1, null);
   return new SalesOrderRequest(r.id(), r.date(), r.customer(), r.phone(), r.address(), r.flock(), r.quantity(),
     r.totalWeight(), r.unitPrice(), r.status(), null, null, null, null, r.cycleId(), null, null, null, List.of(lines));
  }
 }
 private SalesOrderLine line(Long flockId, int count, String weight, String price) {
  return new SalesOrderLine(flockId, "Tên phía khách không đáng tin", count, new BigDecimal(weight), new BigDecimal(price), null, null);
 }
 @Test void detailLinesKeepTheirPricesAndServerComputesTotals() {
  var f = new HarvestFixture();
  f.birds.get(0).setName("Trống"); f.birds.get(1).setName("Mái");
  var order = f.service.create(f.lines(line(1L, 100, "200.125", "60000"), line(2L, 200, "350.375", "50000")));
  assertEquals(300, order.getQuantity()); assertEquals(0, new BigDecimal("550.500").compareTo(order.getTotalWeight()));
  assertEquals(0, new BigDecimal("29526250").compareTo(order.getTotalAmount()));
  assertEquals(order.getTotalAmount(), order.getPaidAmount());
  assertEquals(List.of(1123, 1031, 546), f.birds.stream().map(Flock::getQuantity).toList());
  assertEquals(List.of(new BigDecimal("60000"), new BigDecimal("50000")), f.saved.stream().map(FlockMovement::getUnitPrice).toList());
  assertEquals(List.of("Trống", "Mái"), order.getItems().stream().map(SalesOrderLine::flockName).toList());
 }
 @Test void repeatedFlockLinesCheckCumulativeStockBeforeAnyMovement() {
  var f = new HarvestFixture();
  var error = assertThrows(BadRequestException.class, () -> f.service.create(f.lines(line(1L, 1000, "2000", "60000"), line(1L, 224, "448", "70000"))));
  assertEquals("MSG27", error.getErrorCode()); assertTrue(error.getMessage().contains("Dòng 2"));
  assertEquals(List.of(1223, 1231, 546), f.birds.stream().map(Flock::getQuantity).toList());
  verify(f.movements, never()).save(any()); verify(f.flocks, never()).save(any());
 }
 @Test void genderGroupAndSpecificLineShareTheSameStockPlan() {
  var f = new HarvestFixture();
  var group = new SalesOrderLine(null, null, 1200, new BigDecimal("2400"), new BigDecimal("60000"), null, null, FlockGender.MALE);
  assertThrows(BadRequestException.class, () -> f.service.create(f.lines(group, line(1L, 24, "48", "70000"))));
  verify(f.movements, never()).save(any());
  var order = f.service.create(f.lines(group, line(1L, 23, "46", "70000")));
  assertEquals(1223, order.getQuantity()); assertEquals(List.of(0, 1231, 546), f.birds.stream().map(Flock::getQuantity).toList());
 }
 @Test void updatingMultipleLinesReturnsEveryAllocationThenAppliesNewLines() {
  var f = new HarvestFixture();
  var order = f.service.create(f.lines(line(1L, 100, "200", "60000"), line(2L, 200, "400", "50000")));
  when(f.orders.findForUpdate("multi")).thenReturn(Optional.of(order));
  when(f.movements.findAllBySalesOrderIdOrderByIdAsc("multi")).thenReturn(List.copyOf(f.saved));
  f.saved.clear();
  f.service.update("multi", f.lines(line(3L, 50, "100", "70000")));
  assertEquals(List.of(1223, 1231, 496), f.birds.stream().map(Flock::getQuantity).toList());
  assertEquals(2950, f.barn.getCurrentQuantity()); assertEquals(1, f.saved.size());
 }
 @Test void genderCountsDeductFromMatchingFlocksAndLeaveMixedUntouched() {
  var f = new HarvestFixture();
  var order = f.service.create(f.request(1200, null, 500, 700));
  assertEquals(List.of(723, 531, 546), f.birds.stream().map(Flock::getQuantity).toList());
  assertEquals(List.of(500, 700), f.saved.stream().map(FlockMovement::getQuantity).toList());
  assertEquals(500, order.getMaleQuantity()); assertEquals(700, order.getFemaleQuantity());
  assertEquals(1800, f.barn.getCurrentQuantity());
  assertEquals(0, order.getTotalWeight().compareTo(f.saved.stream().map(FlockMovement::getWeightKg).reduce(BigDecimal.ZERO, BigDecimal::add)));
 }
 @Test void femaleOnlySaleSkipsEarlierMaleFlock() {
  var f = new HarvestFixture(); f.service.create(f.request(200, null, 0, 200));
  assertEquals(List.of(1223, 1031, 546), f.birds.stream().map(Flock::getQuantity).toList());
  assertEquals(1, f.saved.size()); assertSame(f.birds.get(1), f.saved.get(0).getFlock());
 }
 @Test void genderShortageDoesNotBorrowFromMixedFlockEvenIfCycleTotalIsEnough() {
  var f = new HarvestFixture();
  var error = assertThrows(BadRequestException.class, () -> f.service.create(f.request(1500, null, 1500, 0)));
  assertEquals("MSG27", error.getErrorCode()); assertTrue(error.getMessage().contains("1223 con trống"));
  assertEquals(List.of(1223, 1231, 546), f.birds.stream().map(Flock::getQuantity).toList());
  verify(f.flocks, never()).save(any()); verify(f.movements, never()).save(any());
 }
 @Test void multipleMatchingGenderFlocksFollowImportOrder() {
  var f = new HarvestFixture(); f.birds.get(2).setGender(FlockGender.MALE);
  f.service.create(f.request(1500, null, 1500, 0));
  assertEquals(List.of(0, 1231, 269), f.birds.stream().map(Flock::getQuantity).toList());
  assertEquals(List.of(1223, 277), f.saved.stream().map(FlockMovement::getQuantity).toList());
 }
 @Test void explicitMixedFlockCanBeChosenWhenItsSexCompositionIsNotTracked() {
  var f = new HarvestFixture(); f.service.create(f.request(300, 3L, 100, 200));
  assertEquals(List.of(1223, 1231, 246), f.birds.stream().map(Flock::getQuantity).toList());
 }
 @Test void incompatibleGenderCountsCannotBeSoldFromSelectedFlock() {
  var f = new HarvestFixture();
  assertThrows(BadRequestException.class, () -> f.service.create(f.request(300, 2L, 100, 200)));
  verify(f.flocks, never()).save(any());
 }
 @Test void incompleteNegativeOrUnbalancedGenderCountsAreRejectedBeforeWriting() {
  var f = new HarvestFixture();
  for (Integer[] counts : new Integer[][]{{100, null}, {-1, 101}, {100, 101}}) {
   assertThrows(BadRequestException.class, () -> f.service.create(f.request(100, null, counts[0], counts[1])));
  }
  verifyNoInteractions(f.customers); verify(f.flocks, never()).save(any());
 }
 @Test void updatingGenderSaleRestoresTheOriginalGenderAllocations() {
  var f = new HarvestFixture(); var order = f.service.create(f.request(1200, null, 500, 700));
  var old = List.copyOf(f.saved);
  when(f.orders.findForUpdate("multi")).thenReturn(Optional.of(order));
  when(f.movements.findAllBySalesOrderIdOrderByIdAsc("multi")).thenReturn(old);
  f.saved.clear(); f.service.update("multi", f.request(100, null, 0, 100));
  assertEquals(List.of(1223, 1131, 546), f.birds.stream().map(Flock::getQuantity).toList());
  assertEquals(0, order.getMaleQuantity()); assertEquals(100, order.getFemaleQuantity());
  assertEquals(2900, f.barn.getCurrentQuantity());
 }
 @Test void cannotEraseGenderCountsAndSilentlySwitchAnExistingSaleToCycleFifo() {
  var f = new HarvestFixture(); var order = f.service.create(f.request(1200, null, 500, 700));
  when(f.orders.findForUpdate("multi")).thenReturn(Optional.of(order));
  assertThrows(BadRequestException.class, () -> f.service.update("multi", f.request(100, null)));
  assertEquals(List.of(723, 531, 546), f.birds.stream().map(Flock::getQuantity).toList());
 }
 @Test void sellsEntireCycleAcrossThreeFlocksAndClosesCycle() {
  var f = new HarvestFixture();
  var order = f.service.create(f.request(3000, null));
  assertEquals(0, f.barn.getCurrentQuantity());
  assertTrue(f.birds.stream().allMatch(b -> b.getQuantity() == 0 && b.getStatus() == FlockStatus.ARCHIVED));
  assertEquals(List.of(1223, 1231, 546), f.saved.stream().map(FlockMovement::getQuantity).toList());
  assertEquals(0, order.getTotalWeight().compareTo(f.saved.stream().map(FlockMovement::getWeightKg).reduce(BigDecimal.ZERO, BigDecimal::add)));
  assertTrue(f.saved.stream().allMatch(m -> "multi".equals(m.getSalesOrderId())));
  assertSame(f.saved.get(0), order.getHarvestMovement());
  assertEquals(CycleStatus.CLOSED, f.cycle.getStatus());
  assertEquals(order.getDate(), f.cycle.getEndDate());
 }
 @Test void rejectsQuantityAboveTotalCycleStockBeforeDeducting() {
  var f = new HarvestFixture();
  var error = assertThrows(BadRequestException.class, () -> f.service.create(f.request(3001, null)));
  assertEquals("MSG27", error.getErrorCode()); assertTrue(error.getMessage().contains("3000"));
  assertEquals(3000, f.barn.getCurrentQuantity());
  assertEquals(List.of(1223, 1231, 546), f.birds.stream().map(Flock::getQuantity).toList());
  verify(f.flocks, never()).save(any()); verify(f.movements, never()).save(any());
 }
 @Test void specificFlockDeductsOnlyThatFlock() {
  var f = new HarvestFixture(); f.service.create(f.request(1231, 2L));
  assertEquals(List.of(1223, 0, 546), f.birds.stream().map(Flock::getQuantity).toList());
  assertEquals(1769, f.barn.getCurrentQuantity());
  assertEquals(CycleStatus.ACTIVE, f.cycle.getStatus());
  assertEquals(1, f.saved.size()); assertSame(f.birds.get(1), f.saved.get(0).getFlock());
 }
 @Test void specificFlockCannotBorrowStockFromOtherFlocks() {
  var f = new HarvestFixture();
  var error = assertThrows(BadRequestException.class, () -> f.service.create(f.request(1232, 2L)));
  assertEquals("MSG27", error.getErrorCode()); assertTrue(error.getMessage().contains("1231"));
  verify(f.flocks, never()).save(any());
 }
 @Test void rejectsFlockOutsideSelectedCycle() {
  var f = new HarvestFixture();
  assertThrows(BadRequestException.class, () -> f.service.create(f.request(1, 99L)));
  verify(f.flocks, never()).save(any());
 }
 @Test void partialCycleHarvestUsesImportOrder() {
  var f = new HarvestFixture(); f.service.create(f.request(1500, null));
  assertEquals(List.of(0, 954, 546), f.birds.stream().map(Flock::getQuantity).toList());
  assertEquals(List.of(1223, 277), f.saved.stream().map(FlockMovement::getQuantity).toList());
  assertEquals(CycleStatus.ACTIVE, f.cycle.getStatus());
 }
 @Test void updateRestoresAllAllocationsBeforeApplyingReplacementHarvest() {
  var f = new HarvestFixture();
  var order = f.service.create(f.request(3000, null));
  var old = List.copyOf(f.saved);
  when(f.orders.findForUpdate("multi")).thenReturn(Optional.of(order));
  when(f.movements.findAllBySalesOrderIdOrderByIdAsc("multi")).thenReturn(old);
  f.saved.clear();
  f.service.update("multi", f.request(100, 2L));
  assertEquals(List.of(1223, 1131, 546), f.birds.stream().map(Flock::getQuantity).toList());
  assertEquals(2900, f.barn.getCurrentQuantity());
  assertEquals(CycleStatus.ACTIVE, f.cycle.getStatus()); assertNull(f.cycle.getEndDate());
  verify(f.movements).deleteAll(old);
  assertEquals(1, f.saved.size()); assertEquals(100, f.saved.get(0).getQuantity());
 }
 private SalesOrderRequest request(String status, String paid) {
  return new SalesOrderRequest("sale-id", LocalDate.now(), "Buyer", "0912345678", "Address", "Area - Barn - Cycle", 10, new BigDecimal("20"), new BigDecimal("50000"), status, paid == null ? null : new BigDecimal(paid), "note", "0123456789", "Chuyển khoản");
 }
 @Test void partialPaymentAccumulatesExistingCustomerTotals() {
  var orders = mock(SalesOrderRepository.class); var customers = mock(CustomerContactRepository.class);
  when(orders.findById("sale-id")).thenReturn(Optional.empty());
  when(orders.save(any())).thenAnswer(call -> call.getArgument(0));
  var customer = new CustomerContact(); customer.setTotalBought(new BigDecimal("100000")); customer.setDebt(new BigDecimal("50000"));
  when(customers.findTopByPhoneAndNameIgnoreCaseOrderByIdAsc("0912345678", "Buyer")).thenReturn(Optional.of(customer));
  var order = new SalesOrderService(orders, customers, mock(com.farmshift.backendFarmShift.service.SalesInvoiceCodeService.class), mock(com.farmshift.backendFarmShift.service.ocr.WeightSlipStorage.class)).create(request("PARTIAL", "300000"));
  assertEquals(0, new BigDecimal("1000000").compareTo(order.getTotalAmount()));
  assertEquals(0, new BigDecimal("300000").compareTo(order.getPaidAmount()));
  assertEquals(0, new BigDecimal("1100000").compareTo(customer.getTotalBought()));
  assertEquals(0, new BigDecimal("750000").compareTo(customer.getDebt()));
  assertEquals("0123456789", customer.getTaxCode());
  assertEquals("Chuyển khoản", customer.getPaymentMethod());
  assertSame(customer, order.getBuyer());
  assertEquals("Address", customer.getAddress()); verify(customers).save(customer);
 }
 @Test void paidAndDebtCreateCustomersWithCorrectBalances() {
  for (String status : new String[]{"PAID", "DEBT"}) {
   var orders = mock(SalesOrderRepository.class); var customers = mock(CustomerContactRepository.class);
   when(orders.findById(any())).thenReturn(Optional.empty());
   when(customers.findTopByPhoneAndNameIgnoreCaseOrderByIdAsc(any(), any())).thenReturn(Optional.empty());
   when(orders.save(any())).thenAnswer(call -> call.getArgument(0));
   var service = new SalesOrderService(orders, customers, mock(com.farmshift.backendFarmShift.service.SalesInvoiceCodeService.class), mock(com.farmshift.backendFarmShift.service.ocr.WeightSlipStorage.class));
   var order = service.create(request(status, null));
   assertEquals(0, (status.equals("PAID") ? new BigDecimal("1000000") : BigDecimal.ZERO).compareTo(order.getPaidAmount()));
   verify(customers).save(argThat(c -> c.getDebt().compareTo(status.equals("PAID") ? BigDecimal.ZERO : new BigDecimal("1000000")) == 0));
  }
 }
 @Test void invalidPartialPaymentDoesNotWriteAnything() {
  var orders = mock(SalesOrderRepository.class); var customers = mock(CustomerContactRepository.class);
  when(orders.findById(any())).thenReturn(Optional.empty());
  var service = new SalesOrderService(orders, customers, mock(com.farmshift.backendFarmShift.service.SalesInvoiceCodeService.class), mock(com.farmshift.backendFarmShift.service.ocr.WeightSlipStorage.class));
  for (String amount : new String[]{"0", "-1", "1000000", "1000001"}) assertThrows(BadRequestException.class, () -> service.create(request("PARTIAL", amount)));
  verifyNoInteractions(customers); verify(orders, never()).save(any());
 }
 @Test void retryDoesNotAccumulateTwice() {
  var orders = mock(SalesOrderRepository.class); var customers = mock(CustomerContactRepository.class);
  var existing = new SalesOrder(); when(orders.findById("sale-id")).thenReturn(Optional.of(existing));
  assertSame(existing, new SalesOrderService(orders, customers, mock(com.farmshift.backendFarmShift.service.SalesInvoiceCodeService.class), mock(com.farmshift.backendFarmShift.service.ocr.WeightSlipStorage.class)).create(request("PAID", null)));
  verifyNoInteractions(customers);
 }
 @Test void deductsChickensFromBarnAndFlockAndRecordsHarvestMovement() {
  var orders = mock(SalesOrderRepository.class);
  var customers = mock(CustomerContactRepository.class);
  var cycles = mock(FarmingCycleRepository.class);
  var barns = mock(BarnRepository.class);
  var flocks = mock(FlockRepository.class);
  var movements = mock(FlockMovementRepository.class);
  var codes = mock(com.farmshift.backendFarmShift.service.SalesInvoiceCodeService.class);
  var storage = mock(com.farmshift.backendFarmShift.service.ocr.WeightSlipStorage.class);

  when(orders.findById("sale-id")).thenReturn(Optional.empty());
  when(orders.save(any())).thenAnswer(call -> call.getArgument(0));
  when(customers.findTopByPhoneAndNameIgnoreCaseOrderByIdAsc(any(), any())).thenReturn(Optional.empty());
  when(codes.nextCode()).thenReturn("DH000001");
  when(movements.save(any())).thenAnswer(call -> call.getArgument(0));

  Barn barn = new Barn();
  barn.setId(10L);
  barn.setName("Chuồng A1");
  barn.setCurrentQuantity(1000);

  FarmingCycle cycle = new FarmingCycle();
  cycle.setId(5L);
  cycle.setBarn(barn);

  Flock flock = new Flock();
  flock.setId(20L);
  flock.setCycle(cycle);
  flock.setQuantity(1000);
  flock.setStatus(FlockStatus.ACTIVE);

  when(cycles.findById(5L)).thenReturn(Optional.of(cycle));
  when(barns.findByIdForUpdate(10L)).thenReturn(Optional.of(barn));
  when(flocks.findAllByCycleIdForUpdate(5L)).thenReturn(List.of(flock));

  var service = new SalesOrderService(orders, customers, codes, storage, cycles, barns, flocks, movements);
  var req = new SalesOrderRequest("sale-id", LocalDate.now(), "Buyer", "0912345678", "Address", "Khu gà mía - Chuồng A1 - L000005",
          200, new BigDecimal("400"), new BigDecimal("75000"), "PAID", null, "Giao gà sáng sớm", "0123456789", "Tiền mặt", 5L);

  var order = service.create(req);

  assertNotNull(order);
  assertEquals(800, barn.getCurrentQuantity());
  assertEquals(800, flock.getQuantity());
  verify(barns).findByIdForUpdate(10L);
  verify(flocks).findAllByCycleIdForUpdate(5L);
  verify(barns).save(barn);
  verify(flocks).save(flock);
  verify(movements).save(argThat(m ->
          m.getType() == FlockMovementType.HARVEST
                  && m.getQuantity() == 200
                  && m.getWeightKg().compareTo(new BigDecimal("400")) == 0
                  && m.getUnitPrice().compareTo(new BigDecimal("75000")) == 0
  ));
  assertNotNull(order.getHarvestMovement());
  assertEquals(cycle, order.getCycle());
 }
}
