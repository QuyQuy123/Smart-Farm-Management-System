package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
class InventoryItemIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired InventoryItemRepository inventory;
    @Autowired WarehouseCategoryRepository warehouses;
    @Autowired ProductCategoryRepository products;
    @Autowired BrandRepository brands;
    @Autowired MeasurementUnitRepository units;
    @Autowired FarmAreaRepository areas;
    @Autowired BarnRepository barns;
    @Autowired AccountRepository accounts;
    @Autowired RoleRepository roles;
    @Autowired PurchaseInvoiceRepository invoices;
    @Autowired SupplierRepository suppliers;
    @Autowired ProductTypeRepository productTypes;
    Long warehouseId, productId, brandId, unitId;
    static final String API = "/api/inventory-items";

    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void legacyLotsWithoutInvoicesReturnCreatedDateAndStockAsExplicitFallback() throws Exception {
        long id = create();
        var lot = inventory.findById(id).orElseThrow();
        lot.setStock(new BigDecimal("12.345678")); inventory.saveAndFlush(lot);
        mvc.perform(get(API).param("warehouseId", warehouseId.toString()).param("includeReceipts", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].receipt.sourceType").value("SNAPSHOT"))
                .andExpect(jsonPath("$.data[0].receipt.importedDate").value(lot.getCreatedAt().toLocalDate().toString()))
                .andExpect(jsonPath("$.data[0].receipt.quantity").value(12.345678))
                .andExpect(jsonPath("$.data[0].receipt.unit").value("Kg kiểm thử"))
                .andExpect(jsonPath("$.data[0].receipt.price").value(125000.50));
        mvc.perform(get(API + "/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.receipts.length()").value(1));
    }
    @BeforeEach void setup() {
        var warehouse = new WarehouseCategory(); warehouse.setName("Kho kiểm thử"); warehouse.setNameKey("kho kiểm thử"); warehouse = warehouses.saveAndFlush(warehouse); warehouseId = warehouse.getId();
        var product = new ProductCategory(); product.setName("Cám kiểm thử"); product.setNameKey("cám kiểm thử"); product.setWarehouse(warehouse); productId = products.saveAndFlush(product).getId();
        var unit = new MeasurementUnit(); unit.setCode("KG_TEST"); unit.setCodeKey("kg_test"); unit.setName("Kg kiểm thử"); unit.setNameKey("kg kiểm thử"); unitId = units.saveAndFlush(unit).getId();
        var brand = new Brand(); brand.setName("Nhãn hiệu kiểm thử"); brand.setNameKey("nhãn hiệu kiểm thử"); brandId = brands.saveAndFlush(brand).getId();
    }
    String payload(Map<String, Object> overrides) throws Exception {
        var values = new HashMap<String, Object>();
        values.put("warehouseId", warehouseId); values.put("name", "Cám kiểm thử"); values.put("brandId", brandId);
        values.put("unitId", unitId); values.put("price", "125000.50"); values.put("imageUrl", "/img/products/test.jpg"); values.putAll(overrides);
        return mapper.writeValueAsString(values);
    }
    long create() throws Exception {
        var result = mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of("stock", 999))))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.stock").value(0))
            .andExpect(jsonPath("$.data.code").doesNotExist()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }
    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void averagePriceUsesRemainingStockAndDeletedCatalogCanBeCreatedAgain() throws Exception {
        long first = create();
        var depleted = inventory.findById(first).orElseThrow();
        depleted.setPrice(new BigDecimal("335000"));
        inventory.saveAndFlush(depleted);
        var remaining = new InventoryItem();
        remaining.setWarehouse(warehouses.findById(warehouseId).orElseThrow());
        remaining.setProduct(products.findById(productId).orElseThrow());
        remaining.setUnit(units.findById(unitId).orElseThrow());
        remaining.setStock(new BigDecimal("200")); remaining.setPrice(new BigDecimal("345000"));
        long second = inventory.saveAndFlush(remaining).getId();
        mvc.perform(get(API).param("warehouseId", warehouseId.toString()))
                .andExpect(jsonPath("$.data[0].averagePrice").value(345000))
                .andExpect(jsonPath("$.data[1].averagePrice").value(345000));
        depleted.setStock(new BigDecimal("10")); inventory.saveAndFlush(depleted);
        mvc.perform(get(API).param("warehouseId", warehouseId.toString()))
                .andExpect(jsonPath("$.data[0].averagePrice").value(344524));
        depleted.setStock(BigDecimal.ZERO); inventory.saveAndFlush(depleted);
        remaining.setStock(BigDecimal.ZERO); inventory.saveAndFlush(remaining);
        mvc.perform(get(API).param("warehouseId", warehouseId.toString()))
                .andExpect(jsonPath("$.data[0].averagePrice").value(0));
        mvc.perform(delete(API + "/" + first)).andExpect(status().isOk());
        mvc.perform(delete(API + "/" + second)).andExpect(status().isOk());
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of())))
                .andExpect(status().isCreated());
        assertTrue(inventory.findById(first).orElseThrow().isDeleted());
        assertFalse(inventory.findByWarehouse_IdAndProduct_Id(warehouseId, productId).orElseThrow().isDeleted());
    }

    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void crudPersistsPhotoPriceAndReferencesAndStockCannotBeEdited() throws Exception {
        long id = create();
        String code = inventory.findById(id).orElseThrow().getCode();
        assertTrue(code.startsWith("SP"));
        mvc.perform(get(API).param("warehouseId", warehouseId.toString())).andExpect(jsonPath("$.data[0].name").value("Cám kiểm thử"));
        mvc.perform(get(API + "/" + id)).andExpect(jsonPath("$.data.imageUrl").value("/img/products/test.jpg"))
            .andExpect(jsonPath("$.data.unitId").value(unitId)).andExpect(jsonPath("$.data.unitName").value("Kg kiểm thử"))
            .andExpect(jsonPath("$.data.brandName").value("Nhãn hiệu kiểm thử"));
        var item = inventory.findById(id).orElseThrow(); item.setStock(new BigDecimal("7")); inventory.saveAndFlush(item);
        mvc.perform(put(API + "/" + id).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of("price", "250000", "stock", 0))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.stock").value(7)).andExpect(jsonPath("$.data.price").value(250000));
        assertEquals(code, inventory.findById(id).orElseThrow().getCode());
        mvc.perform(delete(API + "/" + id)).andExpect(status().isConflict());
        item = inventory.findById(id).orElseThrow(); item.setStock(BigDecimal.ZERO); inventory.saveAndFlush(item);
        mvc.perform(delete(API + "/" + id)).andExpect(status().isOk());
        mvc.perform(get(API + "/" + id)).andExpect(status().isNotFound());
    }
    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void preventsDuplicatesAndProtectsLinkedCatalogRows() throws Exception {
        create();
        mvc.perform(delete("/api/measurement-units/" + unitId)).andExpect(status().isConflict());
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of()))).andExpect(status().isConflict());
        mvc.perform(delete("/api/product-categories/" + productId)).andExpect(status().isConflict());
        mvc.perform(delete("/api/brands/" + brandId)).andExpect(status().isConflict());
        mvc.perform(delete("/api/warehouse-categories/" + warehouseId)).andExpect(status().isOk());
        mvc.perform(get("/api/warehouse-categories/" + warehouseId)).andExpect(status().isNotFound());
        mvc.perform(get("/api/product-categories/" + productId)).andExpect(jsonPath("$.data.itemCount").value(1));
    }
    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void rejectsNegativePriceAndInvalidReferences() throws Exception {
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of("price", -1)))).andExpect(status().isBadRequest());
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of("price", "1.234")))).andExpect(status().isBadRequest());
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of("brandId", 9999999)))).andExpect(status().isNotFound());
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of("unitId", 9999999)))).andExpect(status().isNotFound());
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of("unitId", "")))).andExpect(status().isBadRequest());
        var other = new WarehouseCategory(); other.setName("Kho khác"); other.setNameKey("kho khác"); other = warehouses.saveAndFlush(other);
        // Cùng một mặt hàng được tồn ở nhiều kho (mỗi kho một dòng tồn).
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of("warehouseId", other.getId())))).andExpect(status().isCreated());
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of("imageUrl", "data:image/png;base64,abc")))).andExpect(status().isBadRequest());
    }
    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void createsTypedNameAndRejectsBlankName() throws Exception {
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of("name", "Hàng nhập mới"))))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.name").value("Hàng nhập mới"));
        assertTrue(products.existsByNameKey("hàng nhập mới"));
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of("name", "   ")))).andExpect(status().isBadRequest());
    }
    @Test @WithMockUser(authorities="ROLE_FARM_WORKER")
    void workerCanReadAllWarehousesWithoutPriceOrReceiptsAndCannotMutate() throws Exception {
        var area = new FarmArea();
        area.setName("Khu được giao");
        area.setNameKey("khu được giao");
        area = areas.saveAndFlush(area);

        var assignedWarehouse = new WarehouseCategory();
        assignedWarehouse.setName("Kho được giao");
        assignedWarehouse.setNameKey("kho được giao");
        assignedWarehouse.setArea(area);
        assignedWarehouse = warehouses.saveAndFlush(assignedWarehouse);

        var assignedBarn = new Barn();
        assignedBarn.setArea(area);
        assignedBarn.setName("Chuồng được giao");
        assignedBarn.setNameKey("chuồng được giao");
        assignedBarn.setStatus(BarnStatus.ACTIVE);
        assignedBarn.setCapacity(1000);
        assignedBarn = barns.saveAndFlush(assignedBarn);

        Role workerRole = roles.findByName("ROLE_FARM_WORKER").orElseGet(() -> roles.save(new Role(null, "ROLE_FARM_WORKER", "Công nhân")));
        Account worker = new Account();
        worker.setEmail("worker.inv@farm.test");
        worker.setFullName("Worker Inventory");
        worker.setPassword("secret");
        worker.setRole(workerRole);
        worker.setIsActive(true);
        worker = accounts.saveAndFlush(worker);
        area.getWorkers().add(worker);
        areas.saveAndFlush(area);

        ProductType pt = new ProductType();
        pt.setName("Nhóm Test Inv");
        pt.setNameKey("nhóm test inv");
        pt = productTypes.saveAndFlush(pt);
        Supplier sup = new Supplier();
        sup.setCode("NCCINV1");
        sup.setName("NCC Test Inv");
        sup.setNameKey("ncc test inv");
        sup.setRepresentative("Rep");
        sup.setPhone("0912345678");
        sup.setProductType(pt);
        sup = suppliers.saveAndFlush(sup);
        PurchaseInvoice inv = new PurchaseInvoice();
        inv.setCode("NHINV1");
        inv.setSupplier(sup);
        inv.setInvoiceDate(java.time.LocalDate.now());
        inv.setTotalAmount(500000L);
        PurchaseInvoiceItem invItem = new PurchaseInvoiceItem(inv, products.findById(productId).orElseThrow(), "Cám kiểm thử", 10.0, "Kg", 50000L, 0.0, 500000L);
        inv.addItem(invItem);
        inv = invoices.saveAndFlush(inv);

        InventoryItem assignedItem = new InventoryItem();
        assignedItem.setWarehouse(assignedWarehouse);
        assignedItem.setProduct(products.findById(productId).orElseThrow());
        assignedItem.setUnit(units.findById(unitId).orElseThrow());
        assignedItem.setPrice(new BigDecimal("50000"));
        assignedItem.setStock(new BigDecimal("10"));
        assignedItem.setPurchaseInvoiceItemId(inv.getItems().getFirst().getId());
        assignedItem = inventory.saveAndFlush(assignedItem);

        InventoryItem unassignedItem = new InventoryItem();
        unassignedItem.setWarehouse(warehouses.findById(warehouseId).orElseThrow());
        unassignedItem.setProduct(products.findById(productId).orElseThrow());
        unassignedItem.setUnit(units.findById(unitId).orElseThrow());
        unassignedItem.setPrice(new BigDecimal("60000"));
        unassignedItem.setStock(new BigDecimal("20"));
        unassignedItem = inventory.saveAndFlush(unassignedItem);

        var workerAuth = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("worker.inv@farm.test")
                .authorities(() -> "ROLE_FARM_WORKER");

        // Workers can read across all warehouses for read-only inventory/internal transfers, while write endpoints stay forbidden
        mvc.perform(get(API).with(workerAuth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].price").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data[0].averagePrice").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data[0].receipt").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(get(API).with(workerAuth).param("warehouseId", warehouseId.toString()).param("includeReceipts", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].stock").value(20))
                .andExpect(jsonPath("$.data[0].price").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data[0].averagePrice").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data[0].receipt").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(get(API + "/" + unassignedItem.getId()).with(workerAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stock").value(20))
                .andExpect(jsonPath("$.data.price").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.receipt").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(post(API).with(workerAuth).contentType(MediaType.APPLICATION_JSON).content(payload(Map.of()))).andExpect(status().isForbidden());
        mvc.perform(delete(API + "/" + assignedItem.getId()).with(workerAuth)).andExpect(status().isForbidden());

        // Assigned warehouse list and detail succeed with quantities only (price and receipt stripped)
        mvc.perform(get(API).with(workerAuth).param("warehouseId", assignedWarehouse.getId().toString()).param("includeReceipts", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].stock").value(10))
                .andExpect(jsonPath("$.data[0].price").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data[0].averagePrice").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data[0].receipt").value(org.hamcrest.Matchers.nullValue()));

        mvc.perform(get(API + "/" + assignedItem.getId()).with(workerAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stock").value(10))
                .andExpect(jsonPath("$.data.price").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.receipt").value(org.hamcrest.Matchers.nullValue()));

        // A newly granted write permission must still respect the worker's assigned warehouses.
        var permissions = com.farmshift.backendFarmShift.security.PermissionCatalog.defaults("ROLE_FARM_WORKER");
        permissions.put("inventory.manage",true); permissions.put("inventory.finance",true);
        mvc.perform(put("/api/role-permissions/ROLE_FARM_WORKER")
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("owner.scope@farm.test").authorities(() -> "ROLE_FARM_OWNER"))
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(new com.farmshift.backendFarmShift.security.RolePermissionService.Update(-1,permissions))))
                .andExpect(status().isOk());
        mvc.perform(put(API + "/" + assignedItem.getId()).with(workerAuth).contentType(MediaType.APPLICATION_JSON)
                .content(payload(Map.of("warehouseId",assignedWarehouse.getId(),"name",assignedItem.getProduct().getName(),"imageUrl","/img/allowed-update.jpg"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.stock").value(10));
        mvc.perform(put(API + "/" + unassignedItem.getId()).with(workerAuth).contentType(MediaType.APPLICATION_JSON)
                .content(payload(Map.of("warehouseId",warehouseId,"name","Không được sửa ngoài kho giao"))))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(authorities="ROLE_ACCOUNTANT")
    void accountantKeepsFullReadAccessWithPricesAndReceipts() throws Exception {
        long id = inventory.saveAndFlush(createEntity(warehouseId, "120000", "5")).getId();
        mvc.perform(get(API)).andExpect(status().isOk());
        mvc.perform(get(API + "/" + id)).andExpect(status().isOk()).andExpect(jsonPath("$.data.price").value(120000));
    }

    private InventoryItem createEntity(Long whId, String price, String stock) {
        InventoryItem item = new InventoryItem();
        item.setWarehouse(warehouses.findById(whId).orElseThrow());
        item.setProduct(products.findById(productId).orElseThrow());
        item.setUnit(units.findById(unitId).orElseThrow());
        item.setPrice(new BigDecimal(price));
        item.setStock(new BigDecimal(stock));
        return item;
    }
    @Test void anonymousCannotRead() throws Exception { mvc.perform(get(API).param("warehouseId", warehouseId.toString())).andExpect(status().is4xxClientError()); }
}
