package com.farmshift.backendFarmShift;
import com.farmshift.backendFarmShift.repository.CustomerContactRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.MediaType;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
@TestPropertySource(properties={"sales.invoice.seller.name=Test Farm", "sales.invoice.seller.tax-code=SELLER123", "sales.invoice.seller.address=Seller address", "sales.invoice.seller.phone=0912345678", "sales.invoice.seller.fax=02412345678", "sales.invoice.seller.bank-account=123456789"})
class SalesInvoiceIntegrationTest {
 @Autowired jakarta.persistence.EntityManager em;
 @Autowired com.farmshift.backendFarmShift.service.SalesOrderService salesService;
 @Autowired com.farmshift.backendFarmShift.repository.FlockMovementRepository movements;
 @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;

 @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
 void groupedGenderLinesAllocateAcrossMatchingFlocksAndRemainEditable() throws Exception {
  var cycle = salesCycle();
  var birds = em.createQuery("select f from Flock f where f.cycle.id=:id order by f.id", com.farmshift.backendFarmShift.entity.Flock.class)
    .setParameter("id",cycle.getId()).getResultList();
  birds.get(0).setGender(com.farmshift.backendFarmShift.entity.FlockGender.MALE);
  birds.get(1).setGender(com.farmshift.backendFarmShift.entity.FlockGender.MALE);
  birds.get(2).setGender(com.farmshift.backendFarmShift.entity.FlockGender.FEMALE);
  em.flush();
  String id=UUID.randomUUID().toString();
  var request = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.valueToTree(harvestRequest(id,cycle.getId(),2000));
  request.set("items",mapper.valueToTree(java.util.List.of(
    Map.of("gender","MALE","quantity",1800,"totalWeight","3600.125","unitPrice",60000),
    Map.of("gender","FEMALE","quantity",200,"totalWeight","400.250","unitPrice",50000))));
  mvc.perform(post("/api/sales/orders").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
    .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].flockName").value("Trống"))
    .andExpect(jsonPath("$.data.items[0].gender").value("MALE"))
    .andExpect(jsonPath("$.data.items[1].flockName").value("Mái"));
  em.flush(); em.clear();
  var allocations=movements.findAllBySalesOrderIdOrderByIdAsc(id);
  assertEquals(java.util.List.of(1223,577,200),allocations.stream().map(m->m.getQuantity()).toList());
  assertEquals(java.util.List.of("MALE","MALE","FEMALE"),allocations.stream().map(m->m.getFlock().getGender().name()).toList());
  assertEquals(1000,allocations.get(0).getFlock().getCycle().getBarn().getCurrentQuantity());
  request.set("items",mapper.valueToTree(java.util.List.of(Map.of("gender","FEMALE","quantity",300,"totalWeight","600.333","unitPrice",55000))));
  mvc.perform(put("/api/sales/orders/"+id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request))).andExpect(status().isOk());
  em.flush(); em.clear();
  var replacement=movements.findAllBySalesOrderIdOrderByIdAsc(id);
  assertEquals(1,replacement.size()); assertEquals(300,replacement.get(0).getQuantity());
  assertEquals(com.farmshift.backendFarmShift.entity.FlockGender.FEMALE,replacement.get(0).getFlock().getGender());
  assertEquals(2700,replacement.get(0).getFlock().getCycle().getBarn().getCurrentQuantity());
 }

 @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
 void mixedGroupsNeverBorrowFromMaleFlocksAndCumulativeOverdrawDoesNotWriteMovements() throws Exception {
  var cycle=salesCycle();
  var birds=em.createQuery("select f from Flock f where f.cycle.id=:id order by f.id",com.farmshift.backendFarmShift.entity.Flock.class)
    .setParameter("id",cycle.getId()).getResultList();
  birds.get(0).setGender(com.farmshift.backendFarmShift.entity.FlockGender.MALE); em.flush();
  String id=UUID.randomUUID().toString();
  var request=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.valueToTree(harvestRequest(id,cycle.getId(),1800));
  request.set("items",mapper.valueToTree(java.util.List.of(
    Map.of("gender","MIXED","quantity",1700,"totalWeight",3400,"unitPrice",60000),
    Map.of("gender","MIXED","quantity",100,"totalWeight",200,"unitPrice",60000))));
  mvc.perform(post("/api/sales/orders").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("MSG27"));
  assertTrue(movements.findAllBySalesOrderIdOrderByIdAsc(id).isEmpty());
  request.put("id",UUID.randomUUID().toString());
  request.set("items",mapper.valueToTree(java.util.List.of(Map.of("gender","MIXED","quantity",1500,"totalWeight","3000.555","unitPrice",60000))));
  mvc.perform(post("/api/sales/orders").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
    .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].flockName").value("Xô"));
  var allocations=movements.findAllBySalesOrderIdOrderByIdAsc(request.get("id").asText());
  assertEquals(2,allocations.size());
  assertTrue(allocations.stream().allMatch(m->m.getFlock().getGender()==com.farmshift.backendFarmShift.entity.FlockGender.MIXED));
  var unclassified=request.deepCopy(); unclassified.remove("items");
  mvc.perform(put("/api/sales/orders/"+request.get("id").asText()).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(unclassified)))
    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("MSG07"));
 }

 @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
 @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
 void failedDetailLineEditRollsBackStockOrderAndCustomerDebt() throws Exception {
  var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
  Long cycleId = tx.execute(status -> salesCycle().getId());
  var ids = tx.execute(status -> em.createQuery("select f.id from Flock f where f.cycle.id = :id order by f.id", Long.class)
    .setParameter("id", cycleId).getResultList());
  String id = UUID.randomUUID().toString();
  String buyerName = "Rollback " + id;
  var request = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.valueToTree(harvestRequest(id, cycleId, 1));
  request.put("customer", buyerName); request.put("status", "DEBT");
  request.set("items", mapper.valueToTree(java.util.List.of(
    new com.farmshift.backendFarmShift.entity.SalesOrderLine(ids.get(0), null, 100, new java.math.BigDecimal("200"), new java.math.BigDecimal("60000"), null, null),
    new com.farmshift.backendFarmShift.entity.SalesOrderLine(ids.get(1), null, 200, new java.math.BigDecimal("350"), new java.math.BigDecimal("50000"), null, null))));
  try {
   mvc.perform(post("/api/sales/orders").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request))).andExpect(status().isOk());
   request.set("items", mapper.valueToTree(java.util.List.of(
     new com.farmshift.backendFarmShift.entity.SalesOrderLine(ids.get(0), null, 1224, new java.math.BigDecimal("2400"), new java.math.BigDecimal("60000"), null, null))));
   mvc.perform(put("/api/sales/orders/" + id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request))).andExpect(status().isBadRequest());
   tx.executeWithoutResult(status -> {
    var saved = em.find(com.farmshift.backendFarmShift.entity.SalesOrder.class, id);
    assertEquals(300, saved.getQuantity()); assertEquals(2, saved.getItems().size());
    assertEquals(2, movements.findAllBySalesOrderIdOrderByIdAsc(id).size());
    assertEquals(1123, em.find(com.farmshift.backendFarmShift.entity.Flock.class, ids.get(0)).getQuantity());
    assertEquals(1031, em.find(com.farmshift.backendFarmShift.entity.Flock.class, ids.get(1)).getQuantity());
    assertEquals(2700, saved.getCycle().getBarn().getCurrentQuantity());
    assertEquals(0, new java.math.BigDecimal("29500000").compareTo(saved.getBuyer().getDebt()));
   });
  } finally {
   tx.executeWithoutResult(status -> {
    var saved = em.find(com.farmshift.backendFarmShift.entity.SalesOrder.class, id);
    if (saved != null) {
     var buyer = saved.getBuyer(); saved.setHarvestMovement(null); em.flush();
     em.createQuery("delete from FlockMovement m where m.salesOrderId = :id").setParameter("id", id).executeUpdate();
     em.remove(saved); em.flush(); em.remove(buyer);
    }
    var cycle = em.find(com.farmshift.backendFarmShift.entity.FarmingCycle.class, cycleId);
    var barn = cycle.getBarn(); var area = barn.getArea();
    em.createQuery("delete from Flock f where f.cycle.id = :id").setParameter("id", cycleId).executeUpdate();
    em.remove(cycle); em.remove(barn); em.remove(area);
   });
  }
 }

 @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
 void detailLinesSurviveJsonReloadAndInvoiceKeepsIndividualPrices() throws Exception {
  var cycle = salesCycle();
  var birds = em.createQuery("select f from Flock f where f.cycle.id = :id order by f.id", com.farmshift.backendFarmShift.entity.Flock.class)
    .setParameter("id", cycle.getId()).getResultList();
  var request = mapper.valueToTree(harvestRequest(UUID.randomUUID().toString(), cycle.getId(), 1));
  ((com.fasterxml.jackson.databind.node.ObjectNode) request).set("items", mapper.valueToTree(java.util.List.of(
    new com.farmshift.backendFarmShift.entity.SalesOrderLine(birds.get(0).getId(), null, 100, new java.math.BigDecimal("200.125"), new java.math.BigDecimal("60000"), null, null),
    new com.farmshift.backendFarmShift.entity.SalesOrderLine(birds.get(1).getId(), null, 200, new java.math.BigDecimal("350.374"), new java.math.BigDecimal("50000"), null, null))));
  String id = request.get("id").asText();
  mvc.perform(post("/api/sales/orders").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
    .andExpect(status().isOk()).andExpect(jsonPath("$.data.quantity").value(300))
    .andExpect(jsonPath("$.data.totalAmount").value(29526200));
  em.flush(); em.clear();
  var saved = em.find(com.farmshift.backendFarmShift.entity.SalesOrder.class, id);
  assertEquals(2, saved.getItems().size());
  assertEquals(0, new java.math.BigDecimal("550.499").compareTo(saved.getTotalWeight()));
  assertEquals(0, new java.math.BigDecimal("200.125").compareTo(saved.getItems().get(0).totalWeight()));
  mvc.perform(get("/api/sales/orders/" + id + "/invoice")).andExpect(status().isOk())
    .andExpect(jsonPath("$.data.order.items[0].unitPrice").value(60000))
    .andExpect(jsonPath("$.data.order.items[1].unitPrice").value(50000));
  // The API also rejects a replacement line above its flock's stock.
  ((com.fasterxml.jackson.databind.node.ObjectNode) request).set("items", mapper.valueToTree(java.util.List.of(
    new com.farmshift.backendFarmShift.entity.SalesOrderLine(birds.get(0).getId(), null, 1224, new java.math.BigDecimal("2400"), new java.math.BigDecimal("60000"), null, null))));
  mvc.perform(put("/api/sales/orders/" + id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
    .andExpect(status().isBadRequest());
 }

 @Test void genderAllocationsSurviveReloadAndCanBeEdited() {
  var cycle = salesCycle();
  var birds = em.createQuery("select f from Flock f where f.cycle.id = :id order by f.id", com.farmshift.backendFarmShift.entity.Flock.class)
   .setParameter("id", cycle.getId()).getResultList();
  birds.get(0).setGender(com.farmshift.backendFarmShift.entity.FlockGender.MALE);
  birds.get(1).setGender(com.farmshift.backendFarmShift.entity.FlockGender.FEMALE);
  em.flush();
  String id = UUID.randomUUID().toString();
  var r = harvestRequest(id, cycle.getId(), 1200);
  salesService.create(new com.farmshift.backendFarmShift.dto.request.SalesOrderRequest(r.id(), r.date(), r.customer(), r.phone(), r.address(), r.flock(),
   1200, r.totalWeight(), r.unitPrice(), r.status(), null, null, null, null, cycle.getId(), null, 500, 700));
  em.flush(); em.clear();
  var saved = em.find(com.farmshift.backendFarmShift.entity.SalesOrder.class, id);
  assertEquals(500, saved.getMaleQuantity()); assertEquals(700, saved.getFemaleQuantity());
  var allocations = movements.findAllBySalesOrderIdOrderByIdAsc(id);
  assertEquals(java.util.List.of(500, 700), allocations.stream().map(m -> m.getQuantity()).toList());
  salesService.update(id, new com.farmshift.backendFarmShift.dto.request.SalesOrderRequest(r.id(), r.date(), r.customer(), r.phone(), r.address(), r.flock(),
   100, r.totalWeight(), r.unitPrice(), r.status(), null, null, null, null, r.cycleId(), null, 0, 100));
  em.flush(); em.clear();
  var after = movements.findAllBySalesOrderIdOrderByIdAsc(id);
  assertEquals(1, after.size()); assertEquals(100, after.get(0).getQuantity());
  assertEquals(com.farmshift.backendFarmShift.entity.FlockGender.FEMALE, after.get(0).getFlock().getGender());
  assertEquals(2900, after.get(0).getFlock().getCycle().getBarn().getCurrentQuantity());
 }

 @Test void multiFlockHarvestCanBeReloadedAndEditedWithoutLosingAllocations() throws Exception {
  var cycle = salesCycle();
  Long cycleId = cycle.getId();
  String id = UUID.randomUUID().toString();
  var order = salesService.create(harvestRequest(id, cycleId, 3000));
  em.flush(); em.clear();
  var allocations = movements.findAllBySalesOrderIdOrderByIdAsc(id);
  assertEquals(3, allocations.size());
  assertEquals(java.util.List.of(1223, 1231, 546), allocations.stream().map(m -> m.getQuantity()).toList());
  assertEquals(0, new java.math.BigDecimal("5364.17").compareTo(allocations.stream()
   .map(m -> m.getWeightKg()).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add)));
  assertEquals(com.farmshift.backendFarmShift.entity.CycleStatus.CLOSED,
   em.find(com.farmshift.backendFarmShift.entity.FarmingCycle.class, cycleId).getStatus());
  salesService.update(id, harvestRequest(id, cycleId, 1500));
  em.flush(); em.clear();
  var updated = movements.findAllBySalesOrderIdOrderByIdAsc(id);
  assertEquals(java.util.List.of(1223, 277), updated.stream().map(m -> m.getQuantity()).toList());
  var reopened = em.find(com.farmshift.backendFarmShift.entity.FarmingCycle.class, cycleId);
  assertEquals(com.farmshift.backendFarmShift.entity.CycleStatus.ACTIVE, reopened.getStatus());
  assertNull(reopened.getEndDate());
  assertEquals(1500, reopened.getBarn().getCurrentQuantity());
  assertEquals(0, new java.math.BigDecimal("5364.17").compareTo(updated.stream()
   .map(m -> m.getWeightKg()).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add)));
 }

 @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
 void batchIdAliasUsesTheSameMultiFlockContract() throws Exception {
  var cycle = salesCycle();
  var body = mapper.valueToTree(harvestRequest(UUID.randomUUID().toString(), cycle.getId(), 3000));
  ((com.fasterxml.jackson.databind.node.ObjectNode) body).remove("cycleId");
  ((com.fasterxml.jackson.databind.node.ObjectNode) body).put("batchId", cycle.getId());
  mvc.perform(post("/api/sales/orders").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)))
   .andExpect(status().isOk()).andExpect(jsonPath("$.data.quantity").value(3000))
   .andExpect(jsonPath("$.data.cycleId").value(cycle.getId()));
 }

 private com.farmshift.backendFarmShift.dto.request.SalesOrderRequest harvestRequest(String id, Long cycleId, int quantity) {
  return new com.farmshift.backendFarmShift.dto.request.SalesOrderRequest(id,
   LocalDate.now(com.farmshift.backendFarmShift.service.CycleService.VN_ZONE), "Flock Buyer", "0981234560", "Address",
   "L" + cycleId, quantity, new java.math.BigDecimal("5364.17"), new java.math.BigDecimal("75000"),
   "PAID", null, null, null, null, cycleId);
 }

 private com.farmshift.backendFarmShift.entity.FarmingCycle salesCycle() {
  var area = new com.farmshift.backendFarmShift.entity.FarmArea();
  area.setName("Sales test " + UUID.randomUUID()); area.setNameKey(area.getName()); em.persist(area);
  var barn = new com.farmshift.backendFarmShift.entity.Barn();
  barn.setArea(area); barn.setName("A1"); barn.setNameKey("a1"); barn.setCurrentQuantity(3000);
  barn.setStatus(com.farmshift.backendFarmShift.entity.BarnStatus.ACTIVE); em.persist(barn);
  var cycle = new com.farmshift.backendFarmShift.entity.FarmingCycle();
  cycle.setBarn(barn); cycle.setCycleNumber(1); cycle.setStartDate(LocalDate.of(2026, 9, 30));
  cycle.setStatus(com.farmshift.backendFarmShift.entity.CycleStatus.ACTIVE); em.persist(cycle);
  for (int quantity : new int[]{1223, 1231, 546}) {
   var flock = new com.farmshift.backendFarmShift.entity.Flock();
   flock.setCycle(cycle); flock.setName("Flock " + quantity); flock.setQuantity(quantity); flock.setImportQuantity(quantity);
   flock.setImportDate(cycle.getStartDate()); flock.setAgeAtImport(1); flock.setImportAvgWeight(java.math.BigDecimal.ONE);
   flock.setUnitPrice(java.math.BigDecimal.ZERO); flock.setGender(com.farmshift.backendFarmShift.entity.FlockGender.MIXED);
   flock.setSourceType(com.farmshift.backendFarmShift.entity.FlockSource.PURCHASE);
   flock.setStatus(com.farmshift.backendFarmShift.entity.FlockStatus.ACTIVE); em.persist(flock);
  }
  em.flush();
  return cycle;
 }
 @Autowired MockMvc mvc;
 @Autowired ObjectMapper mapper;
 @Autowired CustomerContactRepository customers;
 @Test @WithMockUser(authorities="ROLE_FARM_OWNER") void persistsCustomerFieldsAndUsesSystemCreationDateAndPublicSellerConfig() throws Exception {
  String id=UUID.randomUUID().toString();
  var body=new java.util.HashMap<String,Object>(Map.of("id",id,"date","2020-01-02","customer","Invoice Buyer","phone","0981234567","address","Buyer address","flock","Area A - Barn A - Cycle A","quantity",10,"totalWeight",20,"unitPrice",50000,"status","DEBT"));
  body.put("status","PARTIAL"); body.put("paidAmount",250000);
  body.put("taxCode","BUYER123"); body.put("paymentMethod","Chuyển khoản");
  mvc.perform(post("/api/sales/orders").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)))
   .andExpect(status().isOk()).andExpect(jsonPath("$.data.createdAt").exists());
  var buyer=customers.findFirstByPhoneAndNameIgnoreCaseOrderByIdAsc("0981234567","Invoice Buyer").orElseThrow();
  assertEquals("BUYER123",buyer.getTaxCode()); assertEquals("Chuyển khoản",buyer.getPaymentMethod());
  mvc.perform(get("/api/sales/orders/"+id+"/invoice")).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.createdDate").value(LocalDate.now(ZoneId.of("Asia/Bangkok")).toString()))
   .andExpect(jsonPath("$.data.seller.name").value("Test Farm"))
   .andExpect(jsonPath("$.data.seller.taxCode").value("SELLER123"))
   .andExpect(jsonPath("$.data.seller.bankAccount").value("123456789"))
   .andExpect(jsonPath("$.data.buyer.name").value("Invoice Buyer"))
   .andExpect(jsonPath("$.data.buyer.taxCode").value("BUYER123"))
   .andExpect(jsonPath("$.data.buyer.paymentMethod").value("Chuyển khoản"))
   .andExpect(jsonPath("$.data.order.quantity").value(10))
   .andExpect(jsonPath("$.data.order.totalWeight").value(20))
   .andExpect(jsonPath("$.data.order.unitPrice").value(50000))
   .andExpect(jsonPath("$.data.order.totalAmount").value(1000000))
   .andExpect(jsonPath("$.data.order.paidAmount").value(250000))
   .andExpect(jsonPath("$.data.order.debtAmount").value(750000));
  buyer.setAddress("Updated database address"); customers.saveAndFlush(buyer);
  mvc.perform(get("/api/sales/orders/"+id+"/invoice")).andExpect(jsonPath("$.data.buyer.address").value("Updated database address"));
 }
 @Test void requiresAuthentication() throws Exception { mvc.perform(get("/api/sales/orders/unknown/invoice")).andExpect(status().is4xxClientError()); }
 @Test @WithMockUser(authorities="ROLE_ACCOUNTANT")
 void allocatesOnePaymentToOldestInvoicesAcrossCustomerNames() throws Exception {
  String phone = "0981234599";
  String firstId = UUID.randomUUID().toString();
  String secondId = UUID.randomUUID().toString();
  String thirdId = UUID.randomUUID().toString();
  createDebtInvoice(thirdId, phone, "Latest buyer", "2020-01-03", 30000000);
  createDebtInvoice(firstId, phone, "Earlier buyer", "2020-01-01", 30000000);
  createDebtInvoice(secondId, phone, "Earlier buyer", "2020-01-02", 40000000);

  var body = mapper.writeValueAsString(Map.of("phone", phone, "amount", 80000000,
   "expectedDebt", 100000000, "paymentMethod", "Chuyển khoản"));
  mvc.perform(post("/api/sales/orders/payments").contentType(MediaType.APPLICATION_JSON).content(body))
   .andExpect(status().isOk())
   .andExpect(jsonPath("$.data[0].id").value(firstId))
   .andExpect(jsonPath("$.data[0].status").value("PAID"))
   .andExpect(jsonPath("$.data[1].id").value(secondId))
   .andExpect(jsonPath("$.data[1].status").value("PAID"))
   .andExpect(jsonPath("$.data[2].id").value(thirdId))
   .andExpect(jsonPath("$.data[2].status").value("PARTIAL"))
   .andExpect(jsonPath("$.data[2].paidAmount").value(10000000));

  mvc.perform(get("/api/sales/orders/" + thirdId + "/invoice")).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.buyer.paymentMethod").value("Chuyển khoản"))
   .andExpect(jsonPath("$.data.order.debtAmount").value(20000000));
  assertEquals(0, customers.findFirstByPhoneAndNameIgnoreCaseOrderByIdAsc(phone, "Earlier buyer").orElseThrow().getDebt().signum());
  assertEquals(0, customers.findFirstByPhoneAndNameIgnoreCaseOrderByIdAsc(phone, "Latest buyer").orElseThrow()
   .getDebt().compareTo(java.math.BigDecimal.valueOf(20000000)));
  mvc.perform(post("/api/sales/orders/payments").contentType(MediaType.APPLICATION_JSON).content(body))
   .andExpect(status().isBadRequest());
 }

 private void createDebtInvoice(String id, String phone, String name, String date, int total) throws Exception {
  var body = Map.of("id", id, "date", date, "customer", name, "phone", phone, "address", "Buyer address",
   "flock", "Area A - Barn A - Cycle A", "quantity", 1, "totalWeight", 1, "unitPrice", total, "status", "DEBT");
  mvc.perform(post("/api/sales/orders").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)))
   .andExpect(status().isOk());
 }
 @Test @WithMockUser(authorities="ROLE_FARM_OWNER") void missingOrderIsNotFound() throws Exception { mvc.perform(get("/api/sales/orders/unknown/invoice")).andExpect(status().isNotFound()); }
}
