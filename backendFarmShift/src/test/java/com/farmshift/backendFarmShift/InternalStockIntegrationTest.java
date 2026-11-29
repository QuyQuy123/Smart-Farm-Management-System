package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.dto.request.InternalStockCategoryRequest;
import com.farmshift.backendFarmShift.dto.request.InternalStockVoucherItemRequest;
import com.farmshift.backendFarmShift.dto.request.InternalStockVoucherRequest;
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
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class InternalStockIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired InternalStockCategoryRepository categoryRepository;
    @Autowired InternalStockVoucherRepository voucherRepository;
    @Autowired WarehouseCategoryRepository warehouseRepository;
    @Autowired ProductCategoryRepository productCategoryRepository;
    @Autowired InventoryItemRepository inventoryItemRepository;
    @Autowired FarmAreaRepository areaRepository;
    @Autowired BarnRepository barnRepository;
    @Autowired FarmingCycleRepository cycleRepository;
    @Autowired CycleExpenseRepository cycleExpenseRepository;

    private WarehouseCategory warehouseFeed;
    private WarehouseCategory warehouseBackup;
    private ProductCategory productHigro;

    @BeforeEach
    void setUp() {
        warehouseFeed = new WarehouseCategory();
        warehouseFeed.setName("Kho Cám Test");
        warehouseFeed.setNameKey("kho cám test");
        warehouseFeed = warehouseRepository.save(warehouseFeed);

        warehouseBackup = new WarehouseCategory();
        warehouseBackup.setName("Kho Đệm Test");
        warehouseBackup.setNameKey("kho đệm test");
        warehouseBackup = warehouseRepository.save(warehouseBackup);

        productHigro = new ProductCategory();
        productHigro.setName("Cám Higro 01 Test");
        productHigro.setNameKey("cám higro 01 test");
        productHigro.setWarehouse(warehouseFeed);
        productHigro = productCategoryRepository.save(productHigro);
    }

    @Test
    @WithMockUser(authorities = "ROLE_FARM_OWNER")
    void depletedLotCanBeDeletedAndOriginalVoucherStillRestoresIt() throws Exception {
        var lot = new InventoryItem();
        lot.setWarehouse(warehouseFeed);
        lot.setProduct(productHigro);
        lot.setPrice(new BigDecimal("335000"));
        lot.setStock(new BigDecimal("10"));
        long lotId = inventoryItemRepository.saveAndFlush(lot).getId();
        String code = lot.getCode();
        var request = java.util.Map.of("movementType", "EXPORT", "categoryId", categoryRepository.findByNameKey("xuất hủy").orElseThrow().getId(),
                "sourceWarehouseId", warehouseFeed.getId(), "movementDate", LocalDate.now().toString(),
                "items", List.of(java.util.Map.of("inventoryItemId", lotId, "productId", productHigro.getId(), "quantity", 10)));
        var result = mvc.perform(post("/api/internal-stock/vouchers").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andReturn();
        long voucherId = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(delete("/api/inventory-items/" + lotId)).andExpect(status().isOk());
        assertTrue(inventoryItemRepository.findById(lotId).orElseThrow().isDeleted());
        mvc.perform(get("/api/inventory-items").param("warehouseId", warehouseFeed.getId().toString()))
                .andExpect(jsonPath("$.data", hasSize(0)));
        mvc.perform(get("/api/internal-stock/vouchers/" + voucherId)).andExpect(status().isOk());
        mvc.perform(post("/api/internal-stock/vouchers/" + voucherId + "/cancel")).andExpect(status().isOk());
        em.flush(); em.clear();
        var restored = inventoryItemRepository.findById(lotId).orElseThrow();
        assertFalse(restored.isDeleted());
        assertEquals(code, restored.getCode());
        assertEquals(0, restored.getStock().compareTo(new BigDecimal("10")));
        assertEquals(0, restored.getPrice().compareTo(new BigDecimal("335000")));
        mvc.perform(get("/api/inventory-items/" + lotId)).andExpect(status().isOk());
        mvc.perform(delete("/api/inventory-items/" + lotId)).andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(authorities = "ROLE_FARM_OWNER")
    void transferAndExportUseSelectedLotAndPreserveOtherPrices() throws Exception {
        var cheap = new InventoryItem(); cheap.setWarehouse(warehouseFeed); cheap.setProduct(productHigro);
        cheap.setPrice(new BigDecimal("300000")); cheap.setStock(new BigDecimal("100"));
        cheap = inventoryItemRepository.saveAndFlush(cheap);
        var expensive = new InventoryItem(); expensive.setWarehouse(warehouseFeed); expensive.setProduct(productHigro);
        expensive.setPrice(new BigDecimal("400000")); expensive.setStock(new BigDecimal("200"));
        expensive = inventoryItemRepository.saveAndFlush(expensive);
        var target = new InventoryItem(); target.setWarehouse(warehouseBackup); target.setProduct(productHigro);
        target.setPrice(new BigDecimal("300000")); target.setStock(BigDecimal.TEN);
        target = inventoryItemRepository.saveAndFlush(target);
        var transfer = new InternalStockVoucherRequest("TRANSFER", categoryRepository.findByNameKey("chuyển kho nội bộ").orElseThrow().getId(),
                warehouseFeed.getId(), warehouseBackup.getId(), null, LocalDate.now(), null, null,
                List.of(new InternalStockVoucherItemRequest(productHigro.getId(), expensive.getId(), null, new BigDecimal("20"), null, null)));
        mvc.perform(post("/api/internal-stock/vouchers").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(transfer)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.totalAmount").value(8000000));
        em.flush(); em.clear();
        assertEquals(180, inventoryItemRepository.findById(expensive.getId()).orElseThrow().getStock().intValue());
        assertEquals(100, inventoryItemRepository.findById(cheap.getId()).orElseThrow().getStock().intValue());
        var targets = inventoryItemRepository.findByWarehouse_IdAndProduct_IdOrderByCreatedAtAscIdAsc(warehouseBackup.getId(), productHigro.getId());
        assertEquals(2, targets.size());
        assertEquals(10, inventoryItemRepository.findById(target.getId()).orElseThrow().getStock().intValue());
        assertTrue(targets.stream().anyMatch(lot -> lot.getPrice().intValue() == 400000 && lot.getStock().intValue() == 20));
        var export = new InternalStockVoucherRequest("EXPORT", categoryRepository.findByNameKey("xuất hủy").orElseThrow().getId(),
                warehouseFeed.getId(), null, null, LocalDate.now(), null, null,
                List.of(new InternalStockVoucherItemRequest(productHigro.getId(), expensive.getId(), null, new BigDecimal("5"), null, null)));
        mvc.perform(post("/api/internal-stock/vouchers").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(export)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.totalAmount").value(2000000));
        em.clear();
        assertEquals(175, inventoryItemRepository.findById(expensive.getId()).orElseThrow().getStock().intValue());
        var ambiguous = new InternalStockVoucherRequest("EXPORT", categoryRepository.findByNameKey("xuất hủy").orElseThrow().getId(),
                warehouseFeed.getId(), null, null, LocalDate.now(), null, null,
                List.of(new InternalStockVoucherItemRequest(productHigro.getId(), null, BigDecimal.ONE, null, null)));
        mvc.perform(post("/api/internal-stock/vouchers").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(ambiguous)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(authorities = "ROLE_FARM_OWNER")
    void defaultSeedCategoriesExistWithVoucherCount() throws Exception {
        mvc.perform(get("/api/internal-stock/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(5)))
                .andExpect(jsonPath("$.data[*].name", hasItems("Xuất hủy", "Chuyển kho nội bộ", "Xuất hao hụt kiểm kê", "Xuất vật tư tiêu hao", "Chuyển sang kho đệm chuồng")))
                .andExpect(jsonPath("$.data[*].movementType", everyItem(anyOf(is("EXPORT"), is("TRANSFER")))))
                .andExpect(jsonPath("$.data[0].voucherCount").value(greaterThanOrEqualTo(0)));
    }

    @Test
    @WithMockUser(authorities = "ROLE_FARM_OWNER")
    void rejectsImportMovementTypeForCategoriesAndVouchers() throws Exception {
        InternalStockCategoryRequest catReq = new InternalStockCategoryRequest(
                "IMPORT",
                "Nhập đầu kì",
                "Không còn hỗ trợ nhập kho nội bộ"
        );
        mvc.perform(post("/api/internal-stock/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(catReq)))
                .andExpect(status().isBadRequest());

        InternalStockCategory exportCat = categoryRepository.findByNameKey("xuất hủy").orElseThrow();
        InternalStockVoucherRequest voucherReq = new InternalStockVoucherRequest(
                "IMPORT",
                exportCat.getId(),
                null,
                warehouseFeed.getId(),
                null,
                LocalDate.now(),
                "Thử tạo phiếu IMPORT",
                null,
                List.of(new InternalStockVoucherItemRequest(
                        productHigro.getId(),
                        null,
                        new BigDecimal("10.000"),
                        new BigDecimal("200000"),
                        null
                ))
        );
        mvc.perform(post("/api/internal-stock/vouchers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(voucherReq)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(authorities = "ROLE_FARM_OWNER")
    void exportDeductsStockAtomicallyAndRejectsInsufficientStockWithMSG27() throws Exception {
        InternalStockCategory exportCat = categoryRepository.findByNameKey("xuất hủy").orElseThrow();

        // Tạo sẵn tồn kho = 10
        InventoryItem stockItem = new InventoryItem();
        stockItem.setWarehouse(warehouseFeed);
        stockItem.setProduct(productHigro);
        stockItem.setStock(new BigDecimal("10.000"));
        stockItem.setPrice(new BigDecimal("300000"));
        stockItem = inventoryItemRepository.save(stockItem);

        // Cố gắng xuất 15 -> Thất bại MSG27
        InternalStockVoucherRequest reqExcess = new InternalStockVoucherRequest(
                "EXPORT",
                exportCat.getId(),
                warehouseFeed.getId(),
                null,
                null,
                LocalDate.now(),
                "Xuất hủy vượt tồn",
                null,
                List.of(new InternalStockVoucherItemRequest(
                        productHigro.getId(),
                        null,
                        new BigDecimal("15.000"),
                        null,
                        null
                ))
        );
        mvc.perform(post("/api/internal-stock/vouchers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(reqExcess)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.not(containsString("MSG27"))))
                .andExpect(jsonPath("$.message", containsString("Tồn kho khả dụng không đủ")))
                .andExpect(jsonPath("$.errorCode").value("MSG27"));

        // Xuất 4 -> Thành công, còn 6
        InternalStockVoucherRequest reqValid = new InternalStockVoucherRequest(
                "EXPORT",
                exportCat.getId(),
                warehouseFeed.getId(),
                null,
                null,
                LocalDate.now(),
                "Xuất hủy hỏng ẩm",
                null,
                List.of(new InternalStockVoucherItemRequest(
                        productHigro.getId(),
                        null,
                        new BigDecimal("4.000"),
                        null,
                        null
                ))
        );
        mvc.perform(post("/api/internal-stock/vouchers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(reqValid)))
                .andExpect(status().isCreated());

        em.clear();
        stockItem = inventoryItemRepository.findById(stockItem.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("6.000").compareTo(stockItem.getStock()));
    }

    @Test
    @WithMockUser(authorities = "ROLE_FARM_OWNER")
    void transferMovesStockAtomicallyBetweenWarehouses() throws Exception {
        InternalStockCategory transferCat = categoryRepository.findByNameKey("chuyển kho nội bộ").orElseThrow();

        // Tạo sẵn tồn kho = 100 tại Kho Cám
        InventoryItem sourceStock = new InventoryItem();
        sourceStock.setWarehouse(warehouseFeed);
        sourceStock.setProduct(productHigro);
        sourceStock.setStock(new BigDecimal("100.000"));
        sourceStock.setPrice(new BigDecimal("320000"));
        sourceStock = inventoryItemRepository.save(sourceStock);

        // Chuyển 30 bao từ Kho Cám sang Kho Đệm
        InternalStockVoucherRequest transferReq = new InternalStockVoucherRequest(
                "TRANSFER",
                transferCat.getId(),
                warehouseFeed.getId(),
                warehouseBackup.getId(),
                null,
                LocalDate.now(),
                "Chuyển sang kho đệm",
                null,
                List.of(new InternalStockVoucherItemRequest(
                        productHigro.getId(),
                        null,
                        new BigDecimal("30.000"),
                        null,
                        null
                ))
        );
        mvc.perform(post("/api/internal-stock/vouchers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(transferReq)))
                .andExpect(status().isCreated());

        em.clear();
        sourceStock = inventoryItemRepository.findById(sourceStock.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("70.000").compareTo(sourceStock.getStock()));

        InventoryItem targetStock = inventoryItemRepository
                .findByWarehouse_IdAndProduct_Id(warehouseBackup.getId(), productHigro.getId())
                .orElseThrow();
        assertEquals(0, new BigDecimal("30.000").compareTo(targetStock.getStock()));
        // Tổng tồn kho toàn trang trại vẫn là 100
        assertEquals(0, new BigDecimal("100.000").compareTo(sourceStock.getStock().add(targetStock.getStock())));
    }

    @Test
    @WithMockUser(authorities = "ROLE_FARM_WORKER")
    void workerCanCreateVoucherWithHiddenFinanceAndCannotCancelOrManageCategories() throws Exception {
        InternalStockCategory exportCat = categoryRepository.findByNameKey("xuất hủy").orElseThrow();

        InventoryItem stockItem = new InventoryItem();
        stockItem.setWarehouse(warehouseFeed);
        stockItem.setProduct(productHigro);
        stockItem.setStock(new BigDecimal("25.000"));
        stockItem.setPrice(new BigDecimal("100000"));
        inventoryItemRepository.saveAndFlush(stockItem);

        InternalStockVoucherRequest req = new InternalStockVoucherRequest(
                "EXPORT",
                exportCat.getId(),
                warehouseFeed.getId(),
                null,
                null,
                LocalDate.now(),
                "Công nhân lập phiếu xuất",
                null,
                List.of(new InternalStockVoucherItemRequest(
                        productHigro.getId(),
                        null,
                        new BigDecimal("10.000"),
                        new BigDecimal("200000"),
                        null
                ))
        );

        // Được phép lập phiếu (201 Created) nhưng ẩn toàn bộ giá vốn / tổng tiền
        String createdBody = mvc.perform(post("/api/internal-stock/vouchers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").isNotEmpty())
                .andExpect(jsonPath("$.data.totalAmount").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.items[0].unitPrice").value(org.hamcrest.Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();

        long createdId = mapper.readTree(createdBody).path("data").path("id").asLong();

        // Vẫn chặn hủy phiếu và tạo danh mục lý do
        mvc.perform(post("/api/internal-stock/vouchers/" + createdId + "/cancel"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/internal-stock/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Lý do thử\",\"movementType\":\"EXPORT\"}"))
                .andExpect(status().isForbidden());

        // GET vouchers: Được phép xem nhưng giá trị tài chính ẩn
        mvc.perform(get("/api/internal-stock/vouchers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray());
    }

    @Test
    @WithMockUser(authorities = "ROLE_FARM_OWNER")
    void voucherCancellationRestoresStock() throws Exception {
        InternalStockCategory exportCat = categoryRepository.findByNameKey("xuất hủy").orElseThrow();

        InventoryItem stockItem = new InventoryItem();
        stockItem.setWarehouse(warehouseFeed);
        stockItem.setProduct(productHigro);
        stockItem.setStock(new BigDecimal("25.000"));
        stockItem.setPrice(new BigDecimal("100000"));
        stockItem = inventoryItemRepository.saveAndFlush(stockItem);

        InternalStockVoucherRequest req = new InternalStockVoucherRequest(
                "EXPORT",
                exportCat.getId(),
                warehouseFeed.getId(),
                null,
                null,
                LocalDate.now(),
                "Xuất để hủy test",
                null,
                List.of(new InternalStockVoucherItemRequest(
                        productHigro.getId(),
                        stockItem.getId(),
                        null,
                        new BigDecimal("10.000"),
                        new BigDecimal("100000"),
                        null
                ))
        );

        var res = mvc.perform(post("/api/internal-stock/vouchers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        long voucherId = mapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();

        em.clear();
        InventoryItem item = inventoryItemRepository.findById(stockItem.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("15.000").compareTo(item.getStock()));

        // Hủy phiếu -> tồn kho hoàn lại 25
        mvc.perform(post("/api/internal-stock/vouchers/" + voucherId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        // Hủy lần 2 phải bị từ chối và không hoàn lại tồn kho thêm lần nữa
        mvc.perform(post("/api/internal-stock/vouchers/" + voucherId + "/cancel"))
                .andExpect(status().isBadRequest());

        em.clear();
        item = inventoryItemRepository.findById(stockItem.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("25.000").compareTo(item.getStock()));
    }

    @Test
    @WithMockUser(authorities = "ROLE_FARM_OWNER")
    void categoryCrudAndSystemProtection() throws Exception {
        // Tạo category mới
        InternalStockCategoryRequest catReq = new InternalStockCategoryRequest(
                "EXPORT",
                "Xuất biếu tặng",
                "Xuất dùng cho đối tác"
        );
        var res = mvc.perform(post("/api/internal-stock/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(catReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Xuất biếu tặng"))
                .andReturn();

        long catId = mapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Xóa category tùy biến -> OK
        mvc.perform(delete("/api/internal-stock/categories/" + catId))
                .andExpect(status().isOk());

        // Xóa category hệ thống -> 409 Conflict
        InternalStockCategory systemCat = categoryRepository.findByNameKey("xuất hủy").orElseThrow();
        mvc.perform(delete("/api/internal-stock/categories/" + systemCat.getId()))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(authorities = "ROLE_FARM_OWNER")
    void exportWithCycleCreatesAndDeletesCycleExpense() throws Exception {
        InternalStockCategory exportCat = categoryRepository.findByNameKey("xuất hủy").orElseThrow();

        // Chuẩn bị khu, chuồng và lứa nuôi
        FarmArea area = new FarmArea();
        area.setName("Khu Test Exp");
        area.setNameKey("khu test exp");
        area = areaRepository.save(area);

        Barn barn = new Barn();
        barn.setArea(area);
        barn.setName("Chuồng Test Chi Phí");
        barn.setNameKey("chuồng test chi phí");
        barn.setStatus(BarnStatus.ACTIVE);
        barn.setCapacity(1000);
        barn.setCurrentQuantity(0);
        barn = barnRepository.save(barn);

        FarmingCycle cycle = new FarmingCycle();
        cycle.setBarn(barn);
        cycle.setCycleNumber(1);
        cycle.setStartDate(LocalDate.now());
        cycle.setStatus(CycleStatus.ACTIVE);
        cycle = cycleRepository.save(cycle);

        // Chuẩn bị tồn kho 20 bao, giá 200,000 đ
        InventoryItem stockItem = new InventoryItem();
        stockItem.setWarehouse(warehouseFeed);
        stockItem.setProduct(productHigro);
        stockItem.setStock(new BigDecimal("20.000"));
        stockItem.setPrice(new BigDecimal("200000"));
        stockItem = inventoryItemRepository.save(stockItem);

        // Xuất hủy 5 bao gắn vào lứa nuôi
        InternalStockVoucherRequest req = new InternalStockVoucherRequest(
                "EXPORT",
                exportCat.getId(),
                warehouseFeed.getId(),
                null,
                cycle.getId(),
                LocalDate.now(),
                "Xuất hủy hỏng hạch toán vào lứa",
                null,
                List.of(new InternalStockVoucherItemRequest(
                        productHigro.getId(),
                        null,
                        new BigDecimal("5.000"),
                        null,
                        null
                ))
        );

        var res = mvc.perform(post("/api/internal-stock/vouchers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.cycleId").value(cycle.getId()))
                .andExpect(jsonPath("$.data.expenseId").isNumber())
                .andExpect(jsonPath("$.data.totalAmount").value(1000000))
                .andReturn();

        long voucherId = mapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
        long expenseId = mapper.readTree(res.getResponse().getContentAsString()).path("data").path("expenseId").asLong();

        em.clear();
        CycleExpense expense = cycleExpenseRepository.findById(expenseId).orElseThrow();
        assertEquals(0, new BigDecimal("1000000.00").compareTo(expense.getAmount()));
        assertEquals(ExpenseCategory.OTHER, expense.getCategory());

        // Hủy phiếu -> xóa cycle expense
        mvc.perform(post("/api/internal-stock/vouchers/" + voucherId + "/cancel"))
                .andExpect(status().isOk());

        em.clear();
        assertTrue(cycleExpenseRepository.findById(expenseId).isEmpty());
    }
}
