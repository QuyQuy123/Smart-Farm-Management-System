package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceItemRequest;
import com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceRequest;
import com.farmshift.backendFarmShift.dto.request.PurchasePaymentRequest;
import com.farmshift.backendFarmShift.dto.request.PurchaseTagRequest;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.ocr.VisionClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@WithMockUser(authorities = {"ROLE_FARM_OWNER", "ROLE_ACCOUNTANT"})
class PurchaseIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired jakarta.persistence.EntityManager entityManager;
    @Autowired ObjectMapper mapper;
    @Autowired PurchaseTagRepository tagRepository;
    @Autowired SupplierRepository supplierRepository;
    @Autowired ProductTypeRepository productTypeRepository;
    @Autowired ProductCategoryRepository productCategoryRepository;
    @Autowired WarehouseCategoryRepository warehouseCategoryRepository;
    @Autowired PurchaseInvoiceRepository invoiceRepository;
    @Autowired InventoryItemRepository inventoryRepository;
    @MockitoBean VisionClient geminiClient;

    private Long supplierId;
    private Long tagId;
    private Long destinationId;

    @Test
    void purchaseAndMergedTransfersExposeTheirOwnReceiptDatesQuantitiesAndOriginalCost() throws Exception {
        var sourceWarehouse = warehouseCategoryRepository.findById(destinationId).orElseThrow();
        var targetWarehouse = new WarehouseCategory();
        targetWarehouse.setName("Kho con lịch sử"); targetWarehouse.setNameKey("kho con lịch sử");
        targetWarehouse = warehouseCategoryRepository.saveAndFlush(targetWarehouse);
        var product = new ProductCategory(); product.setName("Cám lịch sử"); product.setNameKey("cám lịch sử"); product.setWarehouse(sourceWarehouse);
        product = productCategoryRepository.saveAndFlush(product);
        var purchase = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(),
                List.of(new PurchaseInvoiceItemRequest(product.getId(), product.getName(), 100.0, "Kg", 375000L, 0.0, destinationId)),
                0L, 0L, 0L, "Trả sau", "Đã nhập kho", null, null, null, null);
        var purchased = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(purchase)))
                .andExpect(status().isCreated()).andReturn();
        long invoiceId = mapper.readTree(purchased.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(post("/api/purchases/" + invoiceId + "/import-stock")).andExpect(status().isOk());
        var source = inventoryRepository.findByWarehouse_IdAndProduct_Id(destinationId, product.getId()).orElseThrow();
        Long originalPurchaseItemId = source.getPurchaseInvoiceItemId();
        // A legacy display price of zero must not replace a documented purchase cost during transfer.
        source.setPrice(java.math.BigDecimal.ZERO); inventoryRepository.saveAndFlush(source);
        String firstDate = LocalDate.now().minusDays(1).toString();
        String secondDate = LocalDate.now().toString();
        long lastVoucherId = 0;
        for (var receipt : List.of(new String[]{ firstDate, "7.125" }, new String[]{ secondDate, "2.875" })) {
            var request = java.util.Map.of("movementType", "TRANSFER", "categoryId", internalCategories.findByNameKey("chuyển kho nội bộ").orElseThrow().getId(), "sourceWarehouseId", destinationId,
                    "targetWarehouseId", targetWarehouse.getId(), "movementDate", receipt[0],
                    "items", List.of(java.util.Map.of("inventoryItemId", source.getId(), "productId", product.getId(), "quantity", receipt[1], "unitPrice", 99)));
            var transferred = mvc.perform(post("/api/internal-stock/vouchers").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                    .andExpect(status().isCreated()).andReturn();
            lastVoucherId = mapper.readTree(transferred.getResponse().getContentAsString()).path("data").path("id").asLong();
        }
        entityManager.flush(); entityManager.clear();
        var target = inventoryRepository.findByWarehouse_IdAndProduct_Id(targetWarehouse.getId(), product.getId()).orElseThrow();
        assertEquals(0, new java.math.BigDecimal("375000").compareTo(target.getPrice()));
        assertEquals(originalPurchaseItemId, inventoryRepository.findById(source.getId()).orElseThrow().getPurchaseInvoiceItemId());
        // Keep the purchase's unique receipt identity; transfer lines retain the source/target lineage.
        assertNull(target.getPurchaseInvoiceItemId());
        mvc.perform(get("/api/inventory-items").param("warehouseId", destinationId.toString()).param("includeReceipts", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].receipt.sourceType").value("PURCHASE"))
                .andExpect(jsonPath("$.data[0].receipt.importedDate").isNotEmpty())
                .andExpect(jsonPath("$.data[0].receipt.quantity").value(100))
                .andExpect(jsonPath("$.data[0].receipt.price").value(375000));
        // Consumption changes stock, not the quantities that originally arrived.
        inventoryRepository.takeStock(target.getId(), java.math.BigDecimal.ONE); entityManager.clear();
        mvc.perform(get("/api/inventory-items").param("warehouseId", targetWarehouse.getId().toString()).param("includeReceipts", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].stock").value(9))
                .andExpect(jsonPath("$.data[0].receipts.length()").value(2))
                .andExpect(jsonPath("$.data[0].receipts[0].sourceType").value("TRANSFER"))
                .andExpect(jsonPath("$.data[0].receipts[0].invoiceId").value(invoiceId))
                .andExpect(jsonPath("$.data[0].receipts[0].sourceInventoryItemId").value(source.getId()))
                .andExpect(jsonPath("$.data[0].receipts[0].importedDate").value(firstDate))
                .andExpect(jsonPath("$.data[0].receipts[0].quantity").value(7.125))
                .andExpect(jsonPath("$.data[0].receipts[0].price").value(375000))
                .andExpect(jsonPath("$.data[0].receipts[1].importedDate").value(secondDate))
                .andExpect(jsonPath("$.data[0].receipts[1].quantity").value(2.875))
                .andExpect(jsonPath("$.data[0].receipts[1].unit").isNotEmpty());
        mvc.perform(post("/api/internal-stock/vouchers/" + lastVoucherId + "/cancel")).andExpect(status().isOk());
        entityManager.flush(); entityManager.clear();
        mvc.perform(get("/api/inventory-items/" + target.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.receipts.length()").value(1))
                .andExpect(jsonPath("$.data.receipts[0].quantity").value(7.125));
    }

    @BeforeEach
    void setUp() {
        var destination = warehouseCategoryRepository.findByGeneralWarehouseTrue().orElseGet(() -> {
            var general = new WarehouseCategory(); general.setName("Explicit destination"); general.setNameKey("explicit destination");
            general.setGeneralWarehouse(true); return warehouseCategoryRepository.saveAndFlush(general);
        });
        destinationId = destination.getId();
        invoiceRepository.deleteAll();
        inventoryRepository.deleteAll();
        supplierRepository.deleteAll();
        tagRepository.deleteAll();

        ProductType type = new ProductType();
        type.setName("Thức ăn chăn nuôi");
        type.setNameKey("thức ăn chăn nuôi");
        type = productTypeRepository.saveAndFlush(type);

        PurchaseTag tag = new PurchaseTag("Cám thịt", "cám thịt", "#019788", "Cám nuôi thịt");
        tag = tagRepository.saveAndFlush(tag);
        tagId = tag.getId();

        Supplier supplier = new Supplier();
        supplier.setName("Công ty CP Chăn nuôi C.P. Việt Nam");
        supplier.setNameKey("công ty cp chăn nuôi c.p. việt nam");
        supplier.setRepresentative("Trần Văn Đại");
        supplier.setPhone("02438220000");
        supplier.setProductType(type);
        supplier.setAddress("KCN Biên Hòa II, Đồng Nai");
        supplier.getTags().add(tag);
        supplier = supplierRepository.saveAndFlush(supplier);
        supplierId = supplier.getId();
    }

    @Test
    void testPurchaseTagCrudAndUsageCount() throws Exception {
        // List tags
        mvc.perform(get("/api/purchase-tags"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].usageCount").value(1)); // used by supplier

        // Create tag
        var newTagReq = new PurchaseTagRequest("Vắc-xin phòng", "#0288d1", "Vắc-xin định kỳ");
        var postRes = mvc.perform(post("/api/purchase-tags")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(newTagReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Vắc-xin phòng"))
                .andReturn();

        long createdTagId = mapper.readTree(postRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Update tag
        var updateTagReq = new PurchaseTagRequest("Vắc-xin cập nhật", "#0288d1", "Mô tả mới");
        mvc.perform(put("/api/purchase-tags/" + createdTagId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(updateTagReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Vắc-xin cập nhật"));

        // Delete tag
        mvc.perform(delete("/api/purchase-tags/" + createdTagId))
                .andExpect(status().isOk());
    }

    @Test
    void testCreatePurchaseInvoiceAutoCodeAndInventoryIncrease() throws Exception {
        var items = List.of(
                new PurchaseInvoiceItemRequest(null, "Cám Gà thịt Higro 02", 50.0, "Bao (25kg)", 335000L, 0.0, destinationId)
        );
        var req = new PurchaseInvoiceRequest(
                supplierId,
                null,
                LocalDate.now(),
                items,
                0L,
                0L,
                16750000L,
                "Thanh toán hoàn tất",
                "Đã nhập kho",
                "HD001",
                "Nhập cám vỗ béo",
                null,
                List.of(tagId)
        );

        var result = mvc.perform(post("/api/purchases")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value("NH000000"))
                .andExpect(jsonPath("$.data.totalAmount").value(16750000))
                .andExpect(jsonPath("$.data.paidAmount").value(16750000))
                .andExpect(jsonPath("$.data.paymentStatus").value("Thanh toán hoàn tất"))
                .andExpect(jsonPath("$.data.stockStatus").value("Đã nhập kho"))
                .andExpect(jsonPath("$.data.importedDate").value(LocalDate.now(java.time.ZoneId.of("Asia/Bangkok")).toString()))
                .andReturn();

        long invId = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Verify inventory increased
        var stockItem = inventoryRepository.findByProduct_NameContainingIgnoreCase("Higro 02");
        assertFalse(stockItem.isEmpty());
        assertEquals(50.0, stockItem.get(0).getStock().doubleValue());
        assertEquals(335000L, stockItem.get(0).getPrice().longValue());

        // Get by ID
        mvc.perform(get("/api/purchases/" + invId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.supplier").value("Công ty CP Chăn nuôi C.P. Việt Nam"));
    }

    @Test
    void recordsActualImportDateAndPreservesInvoiceDate() throws Exception {
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.of(2020, 1, 2),
                List.of(new PurchaseInvoiceItemRequest(null, "Date test product", 2.0, "Kg", 1000L, 0.0, destinationId)),
                0L, 0L, 0L, "Trả sau", "Chưa nhập kho", null, null, null, null);
        var result = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.importedDate").isEmpty()).andReturn();
        long id = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        String today = LocalDate.now(java.time.ZoneId.of("Asia/Bangkok")).toString();
        mvc.perform(post("/api/purchases/" + id + "/import-stock")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.importedDate").value(today))
                .andExpect(jsonPath("$.data.date").value("2020-01-02"));
        entityManager.flush();
        entityManager.clear();
        mvc.perform(get("/api/purchases/" + id)).andExpect(jsonPath("$.data.importedDate").value(today));
        mvc.perform(get("/api/purchases")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].importedDate").value(today));
        mvc.perform(post("/api/purchases/" + id + "/import-stock"))
                .andExpect(jsonPath("$.data.importedDate").value(today));
    }

    @Test
    void persistsLineDiscountAndRecalculatesNetAmountOnUpdate() throws Exception {
        var row = new PurchaseInvoiceItemRequest(null, "Discounted medicine", 12.0, "Gói", 54000L, 0.0, destinationId, 32400L);
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(), List.of(row),
                10000L, 0L, 0L, "Trả sau", "Chưa nhập kho", null, null, null, null);
        var result = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.items[0].price").value(54000))
                .andExpect(jsonPath("$.data.items[0].amount").value(615600))
                .andExpect(jsonPath("$.data.items[0].discountAmount").value(32400))
                .andExpect(jsonPath("$.data.totalAmount").value(605600)).andReturn();
        long id = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        entityManager.flush(); entityManager.clear();
        mvc.perform(get("/api/purchases/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].discountAmount").value(32400));
        var edit = new com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceEditRequest(
                supplierId, LocalDate.now(), null, null, null, List.of(row), 10000L, 0L);
        mvc.perform(put("/api/purchases/" + id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(edit)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalAmount").value(605600));
        var invalid = new PurchaseInvoiceItemRequest(null, "Invalid discount", 1.0, "Gói", 1000L, 0.0, destinationId, 1001L);
        var bad = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(), List.of(invalid),
                0L, 0L, 0L, "Trả sau", "Chưa nhập kho", null, null, null, null);
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(bad)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void editsMetadataWithoutChangingStockAndDeletesOnlyUnpostedInvoices() throws Exception {
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(),
                List.of(new PurchaseInvoiceItemRequest(null, "Menu action product", 3.0, "Kg", 1000L, 0.0, destinationId)),
                0L, 0L, 0L, "Trả sau", "Chưa nhập kho", null, null, null, null);
        var result = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andReturn();
        long id = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        var edit = new com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceEditRequest(supplierId, LocalDate.of(2026, 1, 2), "REF-EDIT", "Updated note", List.of(tagId), List.of(new PurchaseInvoiceItemRequest(null, "Updated item", 5.0, "Kg", 1000L, 0.0)), 500L, 100L);
        mvc.perform(put("/api/purchases/"+id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(edit)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.note").value("Updated note"))
                .andExpect(jsonPath("$.data.totalAmount").value(4600)).andExpect(jsonPath("$.data.stockStatus").value("Chưa nhập kho"));
        var wrongSupplier = new com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceEditRequest(supplierId + 99999, edit.date(), edit.referenceCode(), edit.note(), edit.tagIds(), edit.items(), 0L, 0L);
        mvc.perform(put("/api/purchases/"+id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(wrongSupplier)))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/purchases/"+id)).andExpect(status().isOk());
        mvc.perform(get("/api/purchases/"+id)).andExpect(status().isNotFound());
        result = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request))).andReturn();
        id = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(post("/api/purchases/"+id+"/pay").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(new PurchasePaymentRequest(100L, "Partial payment"))))
                .andExpect(status().isOk());
        mvc.perform(put("/api/purchases/"+id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(edit))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/purchases/"+id+"/import-stock")).andExpect(status().isOk());
        mvc.perform(delete("/api/purchases/"+id)).andExpect(status().isBadRequest());
        mvc.perform(put("/api/purchases/"+id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(edit)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void selectedProductUsesDatabaseNameAndCorrectWarehouse() throws Exception {
        var warehouse = new WarehouseCategory(); warehouse.setName("Selected warehouse"); warehouse.setNameKey("selected warehouse"); warehouse = warehouseCategoryRepository.saveAndFlush(warehouse);
        var product = new ProductCategory(); product.setName("Selected feed"); product.setNameKey("selected feed"); product.setWarehouse(warehouse); product = productCategoryRepository.saveAndFlush(product);
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(),
                List.of(new PurchaseInvoiceItemRequest(product.getId(), "Untrusted supplied name", 4.0, "Kg", 1000L, 0.0, warehouse.getId())),
                0L, 0L, 0L, "Trả sau", "Đã nhập kho", null, null, null, null);
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.items[0].name").value("Selected feed"));
        var stock = inventoryRepository.findByWarehouse_IdAndProduct_Id(warehouse.getId(), product.getId()).orElseThrow();
        assertEquals(4, stock.getStock().intValue());
        var bad = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(),
                List.of(new PurchaseInvoiceItemRequest(999999L, "Unknown", 1.0, "Kg", 1000L, 0.0)),
                0L, 0L, 0L, "Trả sau", "Chưa nhập kho", null, null, null, null);
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(bad))).andExpect(status().isNotFound());
    }

    @Test
    void sharedProductImportsIntoSelectedWarehouseAfterEditingAndRenaming() throws Exception {
        var original = new WarehouseCategory(); original.setName("Original"); original.setNameKey("original");
        original = warehouseCategoryRepository.saveAndFlush(original);
        var target = new WarehouseCategory(); target.setName("New warehouse"); target.setNameKey("new warehouse");
        target = warehouseCategoryRepository.saveAndFlush(target);
        var product = new ProductCategory(); product.setName("Shared feed"); product.setNameKey("shared feed"); product.setWarehouse(original);
        product = productCategoryRepository.saveAndFlush(product);
        for (var warehouse : List.of(original, target)) {
            var stock = new InventoryItem(); stock.setWarehouse(warehouse); stock.setProduct(product);
            stock.setPrice(java.math.BigDecimal.valueOf(1000)); stock.setStock(java.math.BigDecimal.ZERO);
            inventoryRepository.saveAndFlush(stock);
        }
        var row = new PurchaseInvoiceItemRequest(product.getId(), "Shared feed", 4.0, "Kg", 1000L, 0.0, target.getId());
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(), List.of(row),
                0L, 0L, 0L, "Trả sau", "Chưa nhập kho", null, null, null, null);
        var result = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.items[0].warehouseId").value(target.getId())).andReturn();
        long id = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        var edit = new com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceEditRequest(supplierId, LocalDate.now(), null, "edit", List.of(), List.of(row), 0L, 0L);
        mvc.perform(put("/api/purchases/" + id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(edit)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].warehouseId").value(target.getId()));
        target.setName("Renamed warehouse"); warehouseCategoryRepository.saveAndFlush(target);
        entityManager.flush(); entityManager.clear();
        mvc.perform(post("/api/purchases/" + id + "/import-stock")).andExpect(status().isOk());
        mvc.perform(post("/api/purchases/" + id + "/import-stock")).andExpect(status().isOk());
        assertEquals(4, inventoryRepository.findByWarehouse_IdAndProduct_Id(target.getId(), product.getId()).orElseThrow().getStock().intValue());
        assertEquals(0, inventoryRepository.findByWarehouse_IdAndProduct_Id(original.getId(), product.getId()).orElseThrow().getStock().intValue());
        var invalid = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(),
                List.of(new PurchaseInvoiceItemRequest(product.getId(), "Shared feed", 1.0, "Kg", 1000L, 0.0, 999999L)),
                0L, 0L, 0L, "Trả sau", "Chưa nhập kho", null, null, null, null);
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deletedCatalogIsNotReusedForANewPurchase() throws Exception {
        var warehouse = new WarehouseCategory(); warehouse.setName("Deleted catalog warehouse"); warehouse.setNameKey("deleted catalog warehouse");
        warehouse = warehouseCategoryRepository.saveAndFlush(warehouse);
        var product = new ProductCategory(); product.setName("Deleted catalog feed"); product.setNameKey("deleted catalog feed"); product.setWarehouse(warehouse);
        product = productCategoryRepository.saveAndFlush(product);
        var placeholder = new InventoryItem(); placeholder.setWarehouse(warehouse); placeholder.setProduct(product); placeholder.setPrice(java.math.BigDecimal.TEN);
        long oldId = inventoryRepository.saveAndFlush(placeholder).getId();
        mvc.perform(delete("/api/inventory-items/" + oldId)).andExpect(status().isOk());
        var row = new PurchaseInvoiceItemRequest(product.getId(), product.getName(), 1.0, "Kg", 345000L, 0.0, warehouse.getId());
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(), List.of(row),
                0L, 0L, 0L, "Trả sau", "Đã nhập kho", null, null, null, null);
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
        entityManager.flush(); entityManager.clear();
        var oldLot = inventoryRepository.findById(oldId).orElseThrow();
        assertTrue(oldLot.isDeleted()); assertNull(oldLot.getPurchaseInvoiceItemId());
        assertEquals(0, oldLot.getStock().signum());
        var newLot = inventoryRepository.findByWarehouse_IdAndProduct_Id(warehouse.getId(), product.getId()).orElseThrow();
        assertNotEquals(oldId, newLot.getId()); assertNotNull(newLot.getPurchaseInvoiceItemId());
        assertEquals(345000, newLot.getPrice().intValue()); assertEquals(1, newLot.getStock().intValue());
    }

    @Test
    void purchaseReceiptsKeepSeparateQuantitiesPricesAndMetadata() throws Exception {
        var warehouse = new WarehouseCategory(); warehouse.setName("Lot warehouse"); warehouse.setNameKey("lot warehouse");
        warehouse = warehouseCategoryRepository.saveAndFlush(warehouse);
        var product = new ProductCategory(); product.setName("Lot feed"); product.setNameKey("lot feed"); product.setWarehouse(warehouse);
        product = productCategoryRepository.saveAndFlush(product);
        var placeholder = new InventoryItem(); placeholder.setWarehouse(warehouse); placeholder.setProduct(product);
        placeholder.setPrice(java.math.BigDecimal.valueOf(300000)); placeholder.setImageUrl("/img/feed.jpg");
        placeholder = inventoryRepository.saveAndFlush(placeholder);
        for (long price : List.of(300000L, 400000L, 400000L)) {
            double qty = price == 300000L ? 100.0 : 200.0;
            var row = new PurchaseInvoiceItemRequest(product.getId(), "Lot feed", qty, "Kg", price, 0.0, warehouse.getId());
            var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(), List.of(row),
                    0L, 0L, 0L, "Trả sau", "Đã nhập kho", null, null, null, null);
            var result = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                    .andExpect(status().isCreated()).andReturn();
            long invoiceId = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
            mvc.perform(post("/api/purchases/" + invoiceId + "/import-stock")).andExpect(status().isOk());
        }
        entityManager.flush(); entityManager.clear();
        var lots = inventoryRepository.findByWarehouse_IdAndProduct_IdOrderByCreatedAtAscIdAsc(warehouse.getId(), product.getId());
        assertEquals(3, lots.size());
        assertEquals(placeholder.getId(), lots.get(0).getId());
        assertEquals(100, lots.get(0).getStock().intValue());
        assertEquals(300000, lots.get(0).getPrice().intValue());
        for (var lot : lots.subList(1, 3)) {
            assertEquals(200, lot.getStock().intValue());
            assertEquals(400000, lot.getPrice().intValue());
            assertEquals("/img/feed.jpg", lot.getImageUrl());
            assertNotNull(lot.getPurchaseInvoiceItemId());
        }
        var statistics = entityManager.getEntityManagerFactory().unwrap(org.hibernate.SessionFactory.class).getStatistics();
        boolean statisticsEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            entityManager.clear(); statistics.clear();
            mvc.perform(get("/api/inventory-items").param("warehouseId", warehouse.getId().toString()).param("includeReceipts", "true"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(3))
                    .andExpect(jsonPath("$.data[0].receipt.quantity").value(100))
                    .andExpect(jsonPath("$.data[0].receipt.price").value(300000))
                    .andExpect(jsonPath("$.data[1].receipt.quantity").value(200))
                    .andExpect(jsonPath("$.data[1].receipt.price").value(400000))
                    .andExpect(jsonPath("$.data[0].receipt.invoiceCode").isNotEmpty());
            assertEquals(5, statistics.getPrepareStatementCount(), "one role-policy lookup plus batched purchase and transfer history, independent of lot count");
        } finally {
            statistics.setStatisticsEnabled(statisticsEnabled);
        }
        // A depleted receipt must not be recycled by a later purchase.
        var first = lots.get(0); first.setStock(java.math.BigDecimal.ZERO); inventoryRepository.saveAndFlush(first);
        var row = new PurchaseInvoiceItemRequest(product.getId(), "Lot feed", 1.0, "Kg", 500000L, 0.0, warehouse.getId());
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(), List.of(row),
                0L, 0L, 0L, "Trả sau", "Đã nhập kho", null, null, null, null);
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
        entityManager.flush(); entityManager.clear();
        assertEquals(4, inventoryRepository.findByWarehouse_IdAndProduct_IdOrderByCreatedAtAscIdAsc(warehouse.getId(), product.getId()).size());
        assertEquals(300000, inventoryRepository.findById(first.getId()).orElseThrow().getPrice().intValue());
    }

    @Test
    void supplierNameAloneMustNotChooseAnArbitraryGroup() throws Exception {
        var first = supplierRepository.findById(supplierId).orElseThrow();
        var type = new ProductType(); type.setName("Other supply group"); type.setNameKey("other supply group"); type = productTypeRepository.saveAndFlush(type);
        var second = new Supplier(); second.setName(first.getName()); second.setRepresentative(first.getRepresentative()); second.setPhone(first.getPhone());
        second.setProductType(type); second.setNameKey(com.farmshift.backendFarmShift.service.SupplierService.nameKey(first.getName(), type.getId()));
        second = supplierRepository.saveAndFlush(second);
        var rows = List.of(new PurchaseInvoiceItemRequest(null, "Feed", 1.0, "Kg", 1000L, 0.0));
        var ambiguous = new PurchaseInvoiceRequest(null, first.getName(), LocalDate.now(), rows,
                0L, 0L, 0L, "Trả sau", "Chưa nhập kho", null, null, null, null);
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(ambiguous)))
                .andExpect(status().isBadRequest());
        var chosen = new PurchaseInvoiceRequest(second.getId(), first.getName(), LocalDate.now(), rows,
                0L, 0L, 0L, "Trả sau", "Chưa nhập kho", null, null, null, null);
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(chosen)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.supplierId").value(second.getId()));
    }

    @Test
    void rejectsInvalidNumericAndTextInputs() throws Exception {
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(),
                List.of(new PurchaseInvoiceItemRequest(null, "Validation feed", 2.0, "Kg", 1000L, 0.0)),
                0L, 0L, 0L, "Trả sau", "Chưa nhập kho", "HD-CP-0915", "Nhập 2 kg", null, null);
        for (String field : List.of("discountAmount", "otherCost", "paidAmount")) {
            var json = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.valueToTree(request);
            json.put(field, -1);
            mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(json.toString())).andExpect(status().isBadRequest());
        }
        for (int price : List.of(0, -10)) {
            var json = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.valueToTree(request);
            ((com.fasterxml.jackson.databind.node.ObjectNode) json.path("items").get(0)).put("price", price);
            mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(json.toString())).andExpect(status().isBadRequest());
        }
        var json = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.valueToTree(request);
        json.put("note", "12345");
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(json.toString())).andExpect(status().isBadRequest());
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request))).andExpect(status().isCreated());
    }

    @Test
    void importedCreationDefaultsToConfiguredGeneralWarehouse() throws Exception {
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(com.farmshift.backendFarmShift.service.CycleService.VN_ZONE),
                List.of(new PurchaseInvoiceItemRequest(null, "Missing destination", 2.0, "Kg", 1000L, 0.0)),
                0L, 0L, 0L, "Trả sau", "Đã nhập kho", null, null, null, null);
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.items[0].warehouseId").value(destinationId));
        assertEquals(destinationId, inventoryRepository.findByProduct_NameContainingIgnoreCase("Missing destination").getFirst().getWarehouse().getId());
    }

    @Test
    void pendingInvoiceUsesCurrentGeneralAndPreservesExplicitDestination() throws Exception {
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(com.farmshift.backendFarmShift.service.CycleService.VN_ZONE),
                List.of(new PurchaseInvoiceItemRequest(null, "Default pending row", 2.0, "Kg", 1000L, 0.0),
                        new PurchaseInvoiceItemRequest(null, "Explicit pending row", 3.0, "Kg", 1000L, 0.0, destinationId)),
                0L, 0L, 0L, "Trả sau", "Chưa nhập kho", null, null, null, null);
        var result = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andReturn();
        long id = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        var other = new WarehouseCategory(); other.setName("New general destination"); other.setNameKey("new general destination");
        other = warehouseCategoryRepository.saveAndFlush(other);
        mvc.perform(put("/api/warehouse-categories/" + other.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"New general destination\",\"generalWarehouse\":true}"))
            .andExpect(status().isOk());
        mvc.perform(post("/api/purchases/"+id+"/import-stock")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].warehouseId").value(other.getId()))
            .andExpect(jsonPath("$.data.items[1].warehouseId").value(destinationId));
        assertEquals(other.getId(), inventoryRepository.findByProduct_NameContainingIgnoreCase("Default pending row").getFirst().getWarehouse().getId());
        assertEquals(destinationId, inventoryRepository.findByProduct_NameContainingIgnoreCase("Explicit pending row").getFirst().getWarehouse().getId());
    }

    @Autowired InternalStockCategoryRepository internalCategories;
    @Autowired FarmAreaRepository farmAreas;

    @Test
    void deletingStockedWarehousePreservesLotsDocumentsAndVoucherUndoInGeneralWarehouse() throws Exception {
        var source = new WarehouseCategory(); source.setName("Warehouse to retire"); source.setNameKey("warehouse to retire");
        source = warehouseCategoryRepository.saveAndFlush(source);
        Long sourceId = source.getId();
        var product = new ProductCategory(); product.setName("Retirement feed"); product.setNameKey("retirement feed"); product.setWarehouse(source);
        product = productCategoryRepository.saveAndFlush(product);
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(com.farmshift.backendFarmShift.service.CycleService.VN_ZONE),
                List.of(new PurchaseInvoiceItemRequest(product.getId(), product.getName(), 4.0, "Kg", 1000L, 0.0, sourceId),
                        new PurchaseInvoiceItemRequest(product.getId(), product.getName(), 6.0, "Kg", 2000L, 0.0, sourceId)),
                0L, 0L, 0L, "Trả sau", "Đã nhập kho", null, null, null, null);
        var result = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andReturn();
        long invoiceId = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        var lots = inventoryRepository.findByWarehouse_IdAndProduct_IdOrderByCreatedAtAscIdAsc(sourceId, product.getId());
        Long firstId = lots.getFirst().getId(), secondId = lots.getLast().getId();
        String firstCode = lots.getFirst().getCode();
        var existing = new InventoryItem(); existing.setWarehouse(warehouseCategoryRepository.findById(destinationId).orElseThrow()); existing.setProduct(product);
        existing.setPrice(new java.math.BigDecimal("3000")); existing.setStock(new java.math.BigDecimal("8"));
        Long existingId = inventoryRepository.saveAndFlush(existing).getId();
        var area = new FarmArea(); area.setName("Retirement area"); area.setNameKey("retirement area"); area.getWarehouses().add(source);
        Long areaId = farmAreas.saveAndFlush(area).getId();
        var voucherBody = java.util.Map.of("movementType", "EXPORT", "categoryId", internalCategories.findByMovementType("EXPORT").getFirst().getId(),
                "sourceWarehouseId", sourceId, "movementDate", LocalDate.now(com.farmshift.backendFarmShift.service.CycleService.VN_ZONE).toString(),
                "items", List.of(java.util.Map.of("inventoryItemId", firstId, "productId", product.getId(), "quantity", 1)));
        var voucherResult = mvc.perform(post("/api/internal-stock/vouchers").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(voucherBody)))
                .andExpect(status().isCreated()).andReturn();
        long voucherId = mapper.readTree(voucherResult.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(delete("/api/warehouse-categories/" + sourceId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.targetWarehouseId").value(destinationId)).andExpect(jsonPath("$.data.movedLots").value(2));
        entityManager.flush(); entityManager.clear();
        assertTrue(warehouseCategoryRepository.findById(sourceId).orElseThrow().isDeleted());
        assertEquals(3, inventoryRepository.findByWarehouse_IdAndProduct_IdOrderByCreatedAtAscIdAsc(destinationId, product.getId()).size());
        assertEquals(destinationId, inventoryRepository.findById(firstId).orElseThrow().getWarehouse().getId());
        assertEquals(firstCode, inventoryRepository.findById(firstId).orElseThrow().getCode());
        assertEquals(3, inventoryRepository.findById(firstId).orElseThrow().getStock().intValueExact());
        assertEquals(1000, inventoryRepository.findById(firstId).orElseThrow().getPrice().intValueExact());
        assertEquals(6, inventoryRepository.findById(secondId).orElseThrow().getStock().intValueExact());
        assertEquals(8, inventoryRepository.findById(existingId).orElseThrow().getStock().intValueExact());
        assertTrue(warehouseCategoryRepository.findAllByArea_Id(areaId).stream().anyMatch(w -> w.getId().equals(destinationId)));
        assertEquals(destinationId, productCategoryRepository.findById(product.getId()).orElseThrow().getWarehouse().getId());
        mvc.perform(get("/api/purchases/"+invoiceId)).andExpect(jsonPath("$.data.items[0].warehouseId").value(sourceId));
        mvc.perform(get("/api/internal-stock/vouchers/"+voucherId)).andExpect(status().isOk()).andExpect(jsonPath("$.data.sourceWarehouseId").value(sourceId));
        mvc.perform(post("/api/internal-stock/vouchers/"+voucherId+"/cancel")).andExpect(status().isOk());
        entityManager.flush(); entityManager.clear();
        assertEquals(4, inventoryRepository.findById(firstId).orElseThrow().getStock().intValueExact());
        mvc.perform(delete("/api/warehouse-categories/"+sourceId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alreadyDeleted").value(true)).andExpect(jsonPath("$.data.movedLots").value(0));
        mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/warehouse-categories").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Warehouse to retire\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void preservesOcrRowsAndOnlyIncreasesStockAfterExplicitConfirmation() throws Exception {
        var rows = List.of(
                new PurchaseInvoiceItemRequest(null, "OCR AGR bottle", 2.0, "Chai OCR", 30000L, 0.0),
                new PurchaseInvoiceItemRequest(null, "OCR GRF bottle", 1.0, "Hộp OCR", 130000L, 0.0));
        var request = new PurchaseInvoiceRequest(supplierId, null, LocalDate.now(), rows,
                0L, 0L, 0L, "Trả sau", "Chưa nhập kho", "HD-OCR-NEW", null, null, null);
        var result = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.items[0].name").value("OCR AGR bottle"))
                .andExpect(jsonPath("$.data.items[0].unit").value("Chai OCR"))
                .andExpect(jsonPath("$.data.items[1].name").value("OCR GRF bottle"))
                .andExpect(jsonPath("$.data.totalAmount").value(190000))
                .andExpect(jsonPath("$.data.paidAmount").value(0)).andExpect(jsonPath("$.data.debtAmount").value(190000)).andReturn();
        long id = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        assertTrue(inventoryRepository.findByProduct_NameContainingIgnoreCase("OCR AGR bottle").isEmpty());
        assertFalse(productCategoryRepository.existsByNameKey("ocr agr bottle"));
        long warehouseCount = warehouseCategoryRepository.count();
        assertEquals(warehouseCount, warehouseCategoryRepository.count());
        assertFalse(productCategoryRepository.existsByNameKey("ocr agr bottle"));
        var data = mapper.readTree(result.getResponse().getContentAsString()).path("data");
        long first = data.path("items").get(0).path("id").asLong();
        long second = data.path("items").get(1).path("id").asLong();
        var other = new WarehouseCategory(); other.setName("Other destination"); other.setNameKey("other destination");
        long otherId = warehouseCategoryRepository.saveAndFlush(other).getId();
        var destinations = java.util.Map.of("items", List.of(
            java.util.Map.of("itemId", first, "warehouseId", destinationId),
            java.util.Map.of("itemId", second, "warehouseId", otherId)));
        for (var invalid : List.of(
            List.of(java.util.Map.of("itemId", 999999999L, "warehouseId", destinationId)),
            List.of(java.util.Map.of("itemId", first, "warehouseId", 999999999L)),
            List.of(java.util.Map.of("itemId", first, "warehouseId", destinationId), java.util.Map.of("itemId", first, "warehouseId", otherId)))) {
            mvc.perform(post("/api/purchases/"+id+"/import-stock").contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(java.util.Map.of("items", invalid)))).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/purchases/"+id+"/import-stock").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(destinations))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].warehouseId").value(destinationId))
                .andExpect(jsonPath("$.data.items[1].warehouseId").value(otherId));
        assertEquals(destinationId, inventoryRepository.findByProduct_NameContainingIgnoreCase("OCR AGR bottle").getFirst().getWarehouse().getId());
        assertEquals(otherId, inventoryRepository.findByProduct_NameContainingIgnoreCase("OCR GRF bottle").getFirst().getWarehouse().getId());
        assertEquals(2, inventoryRepository.findByProduct_NameContainingIgnoreCase("OCR AGR bottle").getFirst().getStock().intValue());
        mvc.perform(post("/api/purchases/"+id+"/import-stock")).andExpect(status().isOk());
        assertEquals(2, inventoryRepository.findByProduct_NameContainingIgnoreCase("OCR AGR bottle").getFirst().getStock().intValue());
        mvc.perform(get("/api/purchases/"+id)).andExpect(jsonPath("$.data.items[0].name").value("OCR AGR bottle"));
    }

    @Test
    void testDeferredPaymentAndPayEndpoint() throws Exception {
        var items = List.of(
                new PurchaseInvoiceItemRequest(null, "Cám Gà úm Higro 01", 100.0, "Bao (25kg)", 345000L, 0.0, destinationId)
        );
        var req = new PurchaseInvoiceRequest(
                supplierId,
                null,
                LocalDate.now(),
                items,
                0L,
                0L,
                0L, // 0 paid
                "Trả sau",
                "Đã nhập kho",
                null,
                "Đơn trả sau",
                null,
                null
        );

        var result = mvc.perform(post("/api/purchases")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalAmount").value(34500000))
                .andExpect(jsonPath("$.data.paidAmount").value(0))
                .andExpect(jsonPath("$.data.paymentStatus").value("Trả sau"))
                .andReturn();

        long id = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Make partial payment
        var payReq = new PurchasePaymentRequest(15000000L, "Thanh toán đợt 1");
        mvc.perform(post("/api/purchases/" + id + "/pay")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(payReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paidAmount").value(15000000))
                .andExpect(jsonPath("$.data.paymentStatus").value("Thanh toán một phần"));

        // Make remaining payment
        var payReq2 = new PurchasePaymentRequest(19500000L, "Thanh toán tất toán");
        mvc.perform(post("/api/purchases/" + id + "/pay")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(payReq2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paidAmount").value(34500000))
                .andExpect(jsonPath("$.data.paymentStatus").value("Thanh toán hoàn tất"));
    }

    @Test
    void testCancelProtectionOnFinalizedOrImportedInvoice() throws Exception {
        // 1. Create an invoice marked as IMPORTED
        var items = List.of(
                new PurchaseInvoiceItemRequest(null, "Kháng sinh", 10.0, "Gói", 200000L, 0.0, destinationId)
        );
        var reqImported = new PurchaseInvoiceRequest(
                supplierId, null, LocalDate.now(), items, 0L, 0L, 0L,
                "Chưa thanh toán", "Đã nhập kho", null, null, null, null
        );
        var res1 = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(reqImported))).andReturn();
        long id1 = mapper.readTree(res1.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Cancelling already imported invoice must fail with 400 and MSG39
        mvc.perform(post("/api/purchases/" + id1 + "/cancel"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bản ghi đã quyết toán không thể bị xóa. Vui lòng sử dụng điều chỉnh hoặc đính chính được cấp quyền."));

        // 2. Create an invoice that is NOT imported and NOT paid
        var reqPending = new PurchaseInvoiceRequest(
                supplierId, null, LocalDate.now(), items, 0L, 0L, 0L,
                "Chưa thanh toán", "Chưa nhập kho", null, null, null, null
        );
        var res2 = mvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(reqPending))).andReturn();
        long id2 = mapper.readTree(res2.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Cancelling pending invoice must succeed
        mvc.perform(post("/api/purchases/" + id2 + "/cancel"))
                .andExpect(status().isOk());

        var cancelled = invoiceRepository.findById(id2).orElseThrow();
        assertEquals("Đã hủy", cancelled.getStockStatus());
    }

    @Test
    void testOcrEndpointReturnsSampleData() throws Exception {
        mvc.perform(post("/api/purchases/ocr"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.supplierName").value("Công ty CP Chăn nuôi C.P. Việt Nam"))
                .andExpect(jsonPath("$.data.supplierId").value(supplierId))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.messageCode").value("MSG30"));
    }

    @Test
    void testOcrExtractsUploadedInvoiceWithGemini() throws Exception {
        String aiJson = """
                {
                  "isInvoice": true,
                  "supplierName": "CÔNG TY CỔ PHẦN CHĂN NUÔI C.P. VIỆT NAM",
                  "supplierTaxCode": "3600224423",
                  "invoiceDate": "2026-10-15",
                  "referenceCode": "1C26TAA-00001234",
                  "items": [
                    {"name": "Cám gà thịt 552F", "qty": 20, "unit": "Bao (25kg)", "unitPrice": 300000, "amount": 6000000, "vatRate": 5},
                    {"name": "Vắc-xin Gumboro", "qty": 4, "unit": "Lọ", "unitPrice": null, "amount": 1000000, "vatRate": 5}
                  ],
                  "discountAmount": 200000,
                  "vatAmount": 350000,
                  "otherCost": 100000,
                  "totalAmount": 7250000,
                  "confidence": 0.92,
                  "warnings": ["Chữ ký bị mờ"]
                }
                """;
        when(geminiClient.extractJson(anyString(), any(byte[].class), eq("image/jpeg"), anyMap()))
                .thenReturn(mapper.readTree(aiJson));

        var file = new MockMultipartFile("file", "hoa-don.jpg", "image/jpeg", new byte[]{1, 2, 3});
        mvc.perform(multipart("/api/purchases/ocr").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.supplierId").value(supplierId))
                .andExpect(jsonPath("$.data.supplierName").value("Công ty CP Chăn nuôi C.P. Việt Nam"))
                .andExpect(jsonPath("$.data.invoiceDate").value("2026-10-15"))
                .andExpect(jsonPath("$.data.referenceCode").value("1C26TAA-00001234"))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].price").value(300000))
                .andExpect(jsonPath("$.data.items[1].price").value(250000))
                .andExpect(jsonPath("$.data.discountAmount").value(200000))
                .andExpect(jsonPath("$.data.otherCost").value(450000))
                .andExpect(jsonPath("$.data.totalAmount").value(7250000))
                .andExpect(jsonPath("$.data.confidence").value(92.0))
                .andExpect(jsonPath("$.data.warnings[0]").value("Chữ ký bị mờ"))
                .andExpect(jsonPath("$.data.messageCode").value("MSG30"));
    }

    @Test
    void testOcrRejectsUnsupportedFileType() throws Exception {
        var file = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes());
        mvc.perform(multipart("/api/purchases/ocr").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("OCR_UNSUPPORTED_FILE"));
        verify(geminiClient, never()).extractJson(anyString(), any(), anyString(), anyMap());
    }

    @Test
    void testOcrRejectsNonInvoiceDocument() throws Exception {
        when(geminiClient.extractJson(anyString(), any(byte[].class), eq("application/pdf"), anyMap()))
                .thenReturn(mapper.readTree("{\"isInvoice\": false, \"items\": [], \"confidence\": 10}"));

        var file = new MockMultipartFile("file", "cv.pdf", "application/pdf", new byte[]{1});
        mvc.perform(multipart("/api/purchases/ocr").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("OCR_NOT_INVOICE"));
    }

    @Test
    void testCreatePurchaseInvoiceRejectsUnsafeAttachmentUrlScheme() throws Exception {
        var items = List.of(
                new PurchaseInvoiceItemRequest(null, "Cám Higro 01", 5.0, "Bao (25kg)", 345000L, 0.0, destinationId)
        );
        var req = new PurchaseInvoiceRequest(
                supplierId, null, LocalDate.now(), items, 0L, 0L, 0L,
                "Trả sau", "Chưa nhập kho", null, null, "javascript:alert(1)", null
        );
        mvc.perform(post("/api/purchases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }
}
