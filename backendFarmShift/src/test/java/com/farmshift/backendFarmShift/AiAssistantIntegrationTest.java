package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@WithMockUser(username = "owner@farm.test", authorities = "ROLE_FARM_OWNER")
public class AiAssistantIntegrationTest {

    private static final String ASSISTANT_API = "/api/ai/assistant";
    private static final String CONFIRM_API = "/api/ai/confirm";
    private static final String TRANSCRIBE_API = "/api/ai/transcribe";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Autowired FarmAreaRepository areaRepository;
    @Autowired BarnRepository barnRepository;
    @Autowired FarmingCycleRepository cycleRepository;
    @Autowired FlockRepository flockRepository;
    @Autowired FeedRecordRepository feedRepository;
    @Autowired WeightSampleRepository weightRepository;
    @Autowired FlockMovementRepository movementRepository;
    @Autowired CycleExpenseRepository expenseRepository;
    @Autowired PurchaseInvoiceRepository invoiceRepository;
    @Autowired SupplierRepository supplierRepository;
    @Autowired InventoryItemRepository inventoryRepository;
    @Autowired ProductTypeRepository productTypeRepository;
    @Autowired WarehouseCategoryRepository warehouseCategoryRepository;
    @Autowired ProductCategoryRepository productCategoryRepository;
    @Autowired(required = false) com.farmshift.backendFarmShift.service.ai.AiRateLimiter rateLimiter;

    private Barn barnA1;
    private FarmingCycle cycleA1;
    private Flock flockA1;

    @BeforeEach
    void setUp() throws Exception {
        if (rateLimiter != null) {
            rateLimiter.resetAll();
        }
        // Initialize an Area, Barn (Nhà A1), Active Cycle and Flock
        long areaId = id(postJson("/api/farm-areas", Map.of("name", "Khu Mía Thịt")));
        long barnId = id(postJson("/api/barns", Map.of("areaId", areaId, "name", "Nhà A1", "capacity", 5000, "areaM2", 400)));
        long progId = id(postJson("/api/farming-programs", Map.of("name", "Gà Mía thương phẩm", "breed", "Gà Mía", "durationDays", 90,
                "steps", List.of(Map.of("category", "FEED", "name", "Higro 01", "dayFrom", 1, "dayTo", 14, "quantity", 20, "mealsPerDay", 5)))));

        long cycleId = id(postJson("/api/barns/" + barnId + "/cycles", Map.of("startDate", LocalDate.now().minusDays(5).toString())));
        long flockId = id(postJson("/api/cycles/" + cycleId + "/flocks", Map.of(
                "name", "Đàn gà Nhà A1",
                "programId", progId,
                "gender", "MALE",
                "importDate", LocalDate.now().minusDays(5).toString(),
                "ageAtImport", 1,
                "quantity", 2000,
                "avgWeight", 0.04,
                "unitPrice", 11000,
                "sourceNote", "Dabaco"
        )));

        barnA1 = barnRepository.findById(barnId).orElseThrow();
        cycleA1 = cycleRepository.findById(cycleId).orElseThrow();
        flockA1 = flockRepository.findById(flockId).orElseThrow();
    }

    private ResultActions postJson(String url, Object body) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)));
    }

    private long id(ResultActions result) throws Exception {
        String body = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("data").path("id").asLong();
    }

    @Test
    void testVoiceCommandLogFeed_CreatesFeedRecordInDatabase() throws Exception {
        long initialFeeds = feedRepository.count();

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Ghi cám cho Nhà A1 50 kg cám Higro 01",
                        "currentRoute", "/purchases",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("LOG_FEED"))
                .andExpect(jsonPath("$.actionSummary.barnName").value("Nhà A1"))
                .andExpect(jsonPath("$.uiCommand").value("REFRESH_DATA"));

        assertEquals(initialFeeds + 1, feedRepository.count());
        List<FeedRecord> records = feedRepository.findAll();
        FeedRecord latest = records.get(records.size() - 1);
        assertEquals("Nhà A1", latest.getCycle().getBarn().getName());
        assertEquals(50.0, latest.getQuantityKg().doubleValue(), 0.001);
    }

    @Test
    void testVoiceCommandLogWeight_CreatesWeightSampleInDatabase() throws Exception {
        long initialWeights = weightRepository.count();

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Cân mẫu Nhà A1 trung bình 1.45 kg mẫu 40 con",
                        "currentRoute", "/barns",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("LOG_WEIGHT"))
                .andExpect(jsonPath("$.actionSummary.barnName").value("Nhà A1"))
                .andExpect(jsonPath("$.uiCommand").value("REFRESH_DATA"));

        assertEquals(initialWeights + 1, weightRepository.count());
        List<WeightSample> samples = weightRepository.findAll();
        WeightSample latest = samples.get(samples.size() - 1);
        assertEquals("Nhà A1", latest.getCycle().getBarn().getName());
        assertEquals(1.45, latest.getAvgWeightKg().doubleValue(), 0.001);
        assertEquals(40, latest.getSampleSize());
    }

    @Test
    void testVoiceCommandLogMortality_UpdatesFlockAndBarnQuantity() throws Exception {
        int initialBarnQty = barnA1.getCurrentQuantity();
        int initialFlockQty = flockA1.getQuantity();

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Ghi nhận Nhà A1 hao hụt 2 con",
                        "currentRoute", "/journal",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("LOG_MORTALITY"))
                .andExpect(jsonPath("$.actionSummary.barnName").value("Nhà A1"));

        Barn updatedBarn = barnRepository.findById(barnA1.getId()).orElseThrow();
        Flock updatedFlock = flockRepository.findById(flockA1.getId()).orElseThrow();

        assertEquals(initialBarnQty - 2, updatedBarn.getCurrentQuantity());
        assertEquals(initialFlockQty - 2, updatedFlock.getQuantity());
    }

    @Test
    void testVoiceCommandNavigate_ReturnsCorrectRoute() throws Exception {
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Mở màn hình hóa đơn nhập hàng",
                        "currentRoute", "/barns",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("NAVIGATE_AND_PREFILL"))
                .andExpect(jsonPath("$.navigateTo").value("/purchases"));
    }

    @Test
    void testTranscribeEndpoint_HandlesMissingKeyGracefully() throws Exception {
        MockMultipartFile audioFile = new MockMultipartFile(
                "file",
                "test_audio.webm",
                "audio/webm",
                new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3}
        );

        mvc.perform(multipart(TRANSCRIBE_API).file(audioFile))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fallback").isBoolean())
                .andExpect(jsonPath("$.provider").isNotEmpty());
    }

    @Test
    void testWorkerRole_RejectsFinancialExpenseCommand() throws Exception {
        mvc.perform(post(ASSISTANT_API)
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("worker@farm.test")
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_FARM_WORKER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Ghi chi phí tiền điện Nhà A1 500 nghìn",
                        "currentRoute", "/purchases",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Tài khoản Công nhân không có quyền")));
    }

    @Test
    void testExpensesOutsideCycleCost_AreRefusedAndNotSaved() throws Exception {
        long initialCount = expenseRepository.count();
        for (String message : List.of("Ghi chi phí tiền điện Nhà A1 500 nghìn", "Ghi tiền nước Nhà A1 300 nghìn", "Ghi tiền nhân công Nhà A1 2 triệu")) {
            mvc.perform(post(ASSISTANT_API)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(Map.of("message", message, "currentRoute", "/barns", "autoExecute", true))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.executed").value(false))
                    .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("chưa tính")));
        }
        assertEquals(initialCount, expenseRepository.count());
    }

    @Test
    void testExpenseAboutTheBarnGate_IsNotMistakenForLabor() throws Exception {
        long initialCount = expenseRepository.count();
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "Ghi chi phí làm cổng Nhà A1 500 nghìn", "currentRoute", "/barns", "autoExecute", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true));
        assertEquals(initialCount + 1, expenseRepository.count());
        List<CycleExpense> list = expenseRepository.findAll();
        assertEquals(ExpenseCategory.OTHER, list.get(list.size() - 1).getCategory());
    }

    @Test
    void testUnknownBarn_ReturnsHelpfulMessageWithoutCrashing() throws Exception {
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Ghi cám cho chuồng Z9 50 kg cám Higro 01",
                        "currentRoute", "/barns",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Không tìm thấy chuồng")));
    }

    @Test
    void testVoiceCommandLogFeed_WithBagsConversion() throws Exception {
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Cho chuồng A1 ăn 2 bao cám giai đoạn 2",
                        "currentRoute", "/journal",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("LOG_FEED"))
                .andExpect(jsonPath("$.actionSummary.barnName").value("Nhà A1"))
                .andExpect(jsonPath("$.actionSummary.detail", org.hamcrest.Matchers.containsString("50.0 kg")));

        List<FeedRecord> records = feedRepository.findAll();
        FeedRecord latest = records.get(records.size() - 1);
        assertEquals(50.0, latest.getQuantityKg().doubleValue(), 0.001);
    }

    @Test
    void testVoiceCommandLogExpense_OwnerRole_CreatesExpenseInDatabase() throws Exception {
        long initialCount = expenseRepository.count();

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Ghi chi phí tiền thuốc Nhà A1 500 nghìn",
                        "currentRoute", "/barns",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("LOG_EXPENSE"))
                .andExpect(jsonPath("$.actionSummary.barnName").value("Nhà A1"));

        assertEquals(initialCount + 1, expenseRepository.count());
        List<CycleExpense> list = expenseRepository.findAll();
        CycleExpense latest = list.get(list.size() - 1);
        assertEquals(ExpenseCategory.MEDICINE, latest.getCategory());
        assertEquals(500000L, latest.getAmount().longValue());
    }

    @Test
    void testVoiceCommandImportStock_ExecutesStockImport() throws Exception {
        ProductType pt = new ProductType();
        pt.setName("Thức ăn chăn nuôi");
        pt.setNameKey("thức ăn chăn nuôi");
        pt = productTypeRepository.saveAndFlush(pt);

        Supplier supplier = new Supplier();
        supplier.setName("Công ty Thức ăn CP");
        supplier.setNameKey("công ty thức ăn cp");
        supplier.setRepresentative("Nguyễn Văn A");
        supplier.setPhone("0987654321");
        supplier.setProductType(pt);
        supplier = supplierRepository.saveAndFlush(supplier);

        PurchaseInvoice invoice = new PurchaseInvoice();
        invoice.setCode("NH000088");
        invoice.setSupplier(supplier);
        invoice.setInvoiceDate(LocalDate.now());
        invoice.setStockStatus("Chưa nhập kho");
        invoice.setPaymentStatus("Chưa thanh toán");
        invoice.setTotalAmount(2000000L);
        invoice.setPaidAmount(0L);
        invoice = invoiceRepository.saveAndFlush(invoice);

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Xác nhận nhập kho đơn hàng NH000088",
                        "currentRoute", "/purchases",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("IMPORT_PURCHASE_STOCK"));

        PurchaseInvoice updated = invoiceRepository.findById(invoice.getId()).orElseThrow();
        assertEquals("Đã nhập kho", updated.getStockStatus());
    }

    @Test
    void testVoiceCommandQueryFarmStatus_ReturnsStatus() throws Exception {
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Tình trạng Nhà A1 thế nào?",
                        "currentRoute", "/barns",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("QUERY_FARM_STATUS"))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Nhà A1")));
    }

    @Test
    void testVoiceCommandVetDiagnosis_ReturnsDiseaseProtocol() throws Exception {
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Gà thở khò khè, vươn cổ ngáp",
                        "currentRoute", "/journal",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("VET_DIAGNOSIS"))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("hô hấp")));
    }

    @Test
    void testVoiceCommandNavigateAndPrefill_OpensPurchaseModalWithPrefill() throws Exception {
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Tạo đơn nhập hàng từ công ty Dabaco",
                        "currentRoute", "/purchases",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("NAVIGATE_AND_PREFILL"))
                .andExpect(jsonPath("$.navigateTo").value("/purchases"))
                .andExpect(jsonPath("$.uiCommand").value("OPEN_CREATE_PURCHASE_MODAL"))
                .andExpect(jsonPath("$.prefillData.supplierName", org.hamcrest.Matchers.containsString("Dabaco")));
    }

    @Test
    void testVoiceCommandActiveCycleNotFound_ReturnsHelpfulMessage() throws Exception {
        long areaId = barnA1.getArea().getId();
        long emptyBarnId = id(postJson("/api/barns", Map.of("areaId", areaId, "name", "Nhà Trống B9", "capacity", 3000, "areaM2", 200)));

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Ghi cám cho Nhà Trống B9 50 kg cám Higro 01",
                        "currentRoute", "/journal",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("chưa có lứa nuôi hoạt động")));
    }

    @Test
    void testVoiceCommandContextAwareBarnResolution_LogsFeedWithoutExplicitBarnName() throws Exception {
        // User is viewing /barns/{id} of barnA1 and says "Cho an 40 kg cam Higro 01" without saying "Nhà A1"
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Cho an 40 kg cam Higro 01",
                        "currentRoute", "/barns/" + barnA1.getId(),
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("LOG_FEED"))
                .andExpect(jsonPath("$.actionSummary.barnName").value("Nhà A1"))
                .andExpect(jsonPath("$.actionSummary.kg").value("40.0"));

        List<FeedRecord> records = feedRepository.findAllByCycleIdOrderByRecordDateDescIdDesc(cycleA1.getId());
        assertFalse(records.isEmpty());
        assertEquals(0, records.get(0).getQuantityKg().compareTo(java.math.BigDecimal.valueOf(40.0)));
    }

    @Test
    void testVoiceCommandWithHistory_HandlesMultiTurnConversation() throws Exception {
        List<Map<String, String>> history = List.of(
                Map.of("role", "user", "content", "Nhiệt độ hôm nay thế nào?"),
                Map.of("role", "assistant", "content", "Nhiệt độ các chuồng ổn định 28 độ C.")
        );

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Vậy độ ẩm thì sao?",
                        "currentRoute", "/dashboard",
                        "history", history,
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").isString());
    }

    @Test
    void testVoiceCommandCompleteDailyTasks_SuccessfullyConfirmsTodayTasks() throws Exception {
        // Xác nhận cho ăn phải trừ được kho: gắn cám Higro 01 (bao 25 kg, còn 10 bao) vào bước cho ăn của chương trình.
        long store = id(postJson("/api/warehouse-categories", Map.of("name", "Kho cám AI")));
        WarehouseCategory storeWh = warehouseCategoryRepository.findById(store).orElseThrow();
        storeWh.setArea(barnA1.getArea());
        storeWh.setKind("FEED");
        warehouseCategoryRepository.saveAndFlush(storeWh);
        long bag = id(postJson("/api/measurement-units", Map.of("code", "BAO25AI", "name", "Bao 25kg AI", "contentQuantity", 25, "contentUnit", "KG")));
        long feed = id(postJson("/api/inventory-items", Map.of("warehouseId", store, "name", "Higro 01", "unitId", bag, "price", 335000)));
        InventoryItem feedItem = inventoryRepository.findById(feed).orElseThrow();
        feedItem.setStock(BigDecimal.TEN);
        inventoryRepository.saveAndFlush(feedItem);
        flockRepository.findById(flockA1.getId()).orElseThrow().getProgram().getSteps().forEach(step -> step.setInventoryItem(feedItem));

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Việc hôm nay đã làm xong",
                        "currentRoute", "/today-tasks",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("COMPLETE_DAILY_TASKS"))
                .andExpect(jsonPath("$.uiCommand").value("REFRESH_DATA"))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Đã xác nhận hoàn thành")));

        // Calling it again should acknowledge that all tasks were already completed
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Việc hôm nay đã làm xong",
                        "currentRoute", "/today-tasks",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("COMPLETE_DAILY_TASKS"))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("đã được xác nhận hoàn thành trước đó")));
    }

    @Test
    void testAllTenUserScenarios_WithConfirmationAndExecution() throws Exception {
        // 1. Creating a barn requires an explicit parent area and capacity.
        String barnRes = mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Tạo chuồng B1 thuộc Khu Mía Thịt sức chứa 4800 con diện tích 600m2",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("CREATE_BARN"))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.payload.name").value("Nhà B1"))
                .andExpect(jsonPath("$.pendingAction.payload.floorArea").value(600))
                .andExpect(jsonPath("$.pendingAction.payload.capacity").value(4800))
                .andReturn().getResponse().getContentAsString();

        JsonNode barnPayload = mapper.readTree(barnRes).path("pendingAction").path("payload");
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "confirmAction", true,
                        "pendingActionPayload", mapper.convertValue(barnPayload, Map.class)
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("CREATE_BARN"));
        assertTrue(barnRepository.findAll().stream().anyMatch(b -> b.getName().equalsIgnoreCase("Nhà B1")));

        // 2. Thêm Nhà cung cấp: "Thêm nhà cung cấp cám CP 0912345678"
        String suppRes = mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Thêm nhà cung cấp cám CP 0912345678",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("CREATE_SUPPLIER"))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.payload.name").value("Cám CP"))
                .andExpect(jsonPath("$.pendingAction.payload.phone").value("0912345678"))
                .andReturn().getResponse().getContentAsString();

        JsonNode suppPayload = mapper.readTree(suppRes).path("pendingAction").path("payload");
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "confirmAction", true,
                        "pendingActionPayload", mapper.convertValue(suppPayload, Map.class)
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true));
        assertTrue(supplierRepository.findAll().stream().anyMatch(s -> s.getName().equalsIgnoreCase("Cám CP")));

        // 3. Thêm Khu vực nuôi: "Thêm khu vực Khu Nuôi Gà Thịt"
        String areaRes = mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Thêm khu vực Khu Nuôi Gà Thịt",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("CREATE_AREA"))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.payload.name", org.hamcrest.Matchers.containsString("Khu Nuôi Gà Thịt")))
                .andReturn().getResponse().getContentAsString();

        JsonNode areaPayload = mapper.readTree(areaRes).path("pendingAction").path("payload");
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "confirmAction", true,
                        "pendingActionPayload", mapper.convertValue(areaPayload, Map.class)
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true));
        assertTrue(areaRepository.findAll().stream().anyMatch(a -> a.getName().equalsIgnoreCase("Khu Nuôi Gà Thịt")));

        // 4. Ghi cám chuồng: "Ghi cám Nhà A1 50kg"
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Ghi cám Nhà A1 50kg",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("LOG_FEED"))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.payload.totalKg").value(50.0));

        // 5. Ghi cân mẫu: "Cân mẫu Nhà A1 1.5kg"
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Cân mẫu Nhà A1 1.5kg",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("LOG_WEIGHT"))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.payload.avgWeight").value(1.5));

        // 6. Báo hao hụt: "Báo hao hụt 5 con chuồng A1 do dịch"
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Báo hao hụt 5 con chuồng A1 do dịch",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("LOG_MORTALITY"))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.payload.quantity").value(5))
                .andExpect(jsonPath("$.pendingAction.payload.reason", org.hamcrest.Matchers.containsString("dịch bệnh")));

        // 7. Ghi chi phí: "Ghi chi phí chuồng A1 500k tiền thuốc"
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Ghi chi phí chuồng A1 500k tiền thuốc",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("LOG_EXPENSE"))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.payload.category").value("MEDICINE"))
                .andExpect(jsonPath("$.pendingAction.payload.amount").value(500000));

        // 8. Nhập kho đơn hàng: "Nhận kho đơn NH000003"
        ProductType pt = productTypeRepository.findAll().stream().findFirst().orElseGet(() -> {
            ProductType newPt = new ProductType();
            newPt.setName("Thức ăn chăn nuôi");
            newPt.setNameKey("thức ăn chăn nuôi");
            return productTypeRepository.saveAndFlush(newPt);
        });

        Supplier testSupplier = supplierRepository.findAll().stream().findFirst().orElseGet(() -> {
            Supplier s = new Supplier();
            s.setName("Công ty CP");
            s.setNameKey("công ty cp");
            s.setRepresentative("Nguyễn Văn A");
            s.setPhone("0987654321");
            s.setProductType(pt);
            return supplierRepository.saveAndFlush(s);
        });

        PurchaseInvoice inv3 = new PurchaseInvoice();
        inv3.setCode("NH000003");
        inv3.setSupplier(testSupplier);
        inv3.setInvoiceDate(LocalDate.now());
        inv3.setStockStatus("Chưa nhập kho");
        inv3.setPaymentStatus("Chưa thanh toán");
        inv3.setTotalAmount(3500000L);
        inv3.setPaidAmount(0L);
        invoiceRepository.saveAndFlush(inv3);

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Nhận kho đơn NH000003",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("IMPORT_PURCHASE_STOCK"))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.payload.invoiceCode").value("NH000003"));

        // 9. Hoàn thành việc ngày: "Xong việc hôm nay"
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Xong việc hôm nay",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("COMPLETE_DAILY_TASKS"))
                .andExpect(jsonPath("$.requiresConfirmation").value(true));

        // 10. Hỏi đáp & Tra cứu: "Gà thở khò khè" (Thú y) và "Tồn kho cám CP?" (Tồn kho)
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Gà thở khò khè",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("VET_DIAGNOSIS"))
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.requiresConfirmation").value(false))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("CRD")));

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Tồn kho cám CP?",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("QUERY_FARM_STATUS"))
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.requiresConfirmation").value(false))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Tồn kho thức ăn")));
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // SECTION 8: AUTOMATED INTEGRATION TESTS (DB MUTATION & REVISION CAPABILITY)
    // ─────────────────────────────────────────────────────────────────────────────

    @Test
    void testNaturalLanguageUpdateFeed_ModifiesExistingFeedRecord() throws Exception {
        long initialFeeds = feedRepository.count();

        // Bước 1: Gửi "Cho Nhà A1 ăn 50kg cám Higro 01" -> DB tạo FeedRecord 50 kg
        String res1 = mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Cho Nhà A1 ăn 50kg cám Higro 01",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("LOG_FEED"))
                .andReturn().getResponse().getContentAsString();

        JsonNode node1 = mapper.readTree(res1);
        Map<String, Object> lastContext = mapper.convertValue(node1.path("actionContext"), Map.class);
        assertEquals(initialFeeds + 1, feedRepository.count());

        // Bước 2: Gửi tiếp "À nhầm, sửa lại lượng cám Nhà A1 hôm nay thành 65kg" -> DB cập nhật thành 65.0 kg (chứ không phải tạo thêm dòng mới)
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "À nhầm, sửa lại lượng cám Nhà A1 hôm nay thành 65kg",
                        "lastActionContext", lastContext != null ? lastContext : Map.of(),
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true));

        assertEquals(initialFeeds + 1, feedRepository.count(), "Số lượng FeedRecord không được tăng thêm, mà phải cập nhật bản ghi cũ");
        List<FeedRecord> records = feedRepository.findAll();
        FeedRecord latest = records.get(records.size() - 1);
        assertEquals(65.0, latest.getQuantityKg().doubleValue(), 0.001);
    }

    @Test
    void testNaturalLanguageUpdateBarnCapacity_UpdatesDatabase() throws Exception {
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Cập nhật sức chứa của Nhà A1 thành 6500 con",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("UPDATE_BARN_INFO"));

        Barn updated = barnRepository.findById(barnA1.getId()).orElseThrow();
        assertEquals(6500, updated.getCapacity());
    }

    @Test
    void testNaturalLanguageUpdateInventoryPrice_UpdatesDatabase() throws Exception {
        WarehouseCategory wh = new WarehouseCategory();
        wh.setName("Kho Cám Chính");
        wh.setNameKey("kho cam chinh");
        wh = warehouseCategoryRepository.saveAndFlush(wh);

        ProductCategory prod = new ProductCategory();
        prod.setName("Cám Higro 01");
        prod.setNameKey("cam higro 01");
        prod.setWarehouse(wh);
        prod = productCategoryRepository.saveAndFlush(prod);

        InventoryItem item = new InventoryItem();
        item.setWarehouse(wh);
        item.setProduct(prod);
        item.setPrice(BigDecimal.valueOf(280000));
        item.setStock(BigDecimal.valueOf(500));
        item = inventoryRepository.saveAndFlush(item);

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Đổi giá bán cám Higro 01 lên 350 nghìn",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("UPDATE_INVENTORY_ITEM"));

        InventoryItem updated = inventoryRepository.findById(item.getId()).orElseThrow();
        assertEquals(350000.0, updated.getPrice().doubleValue(), 0.001);
    }

    @Test
    void testNaturalLanguagePayPurchaseInvoice_UpdatesPaidAmountAndStatus() throws Exception {
        ProductType pt = productTypeRepository.findAll().stream().findFirst().orElseGet(() -> {
            ProductType newPt = new ProductType();
            newPt.setName("Thức ăn gia cầm");
            newPt.setNameKey("thức ăn gia cầm");
            return productTypeRepository.saveAndFlush(newPt);
        });

        Supplier testSupplier = supplierRepository.findAll().stream().findFirst().orElseGet(() -> {
            Supplier s = new Supplier();
            s.setName("Công ty Thức ăn CP");
            s.setNameKey("công ty thức ăn cp");
            s.setRepresentative("Nguyễn Văn A");
            s.setPhone("0987654321");
            s.setProductType(pt);
            return supplierRepository.saveAndFlush(s);
        });

        PurchaseInvoice inv = new PurchaseInvoice();
        inv.setCode("NH000003");
        inv.setSupplier(testSupplier);
        inv.setInvoiceDate(LocalDate.now());
        inv.setStockStatus("Chưa nhập kho");
        inv.setPaymentStatus("Chưa thanh toán");
        inv.setTotalAmount(35000000L);
        inv.setPaidAmount(0L);
        invoiceRepository.saveAndFlush(inv);

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Thanh toán 20 triệu cho đơn hàng NH000003",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("PAY_PURCHASE_INVOICE"));

        PurchaseInvoice updated = invoiceRepository.findByCode("NH000003").orElseThrow();
        assertEquals(20000000L, updated.getPaidAmount());
        assertEquals("Thanh toán một phần", updated.getPaymentStatus());
    }

    @Test
    void testVietnameseWordNumbersAndUnits_ParsedCorrectly() throws Exception {
        long initialFeeds = feedRepository.count();

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Cho chuồng A1 ăn hai bao cám Higro 01",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("LOG_FEED"));

        assertEquals(initialFeeds + 1, feedRepository.count());
        List<FeedRecord> records = feedRepository.findAll();
        FeedRecord latest = records.get(records.size() - 1);
        assertEquals(50.0, latest.getQuantityKg().doubleValue(), 0.001);
    }

    @Test
    void testWorkerRoleBlockedFromFinancialMutations() throws Exception {
        WarehouseCategory wh = new WarehouseCategory();
        wh.setName("Kho Thức Ăn");
        wh.setNameKey("kho thuc an");
        wh = warehouseCategoryRepository.saveAndFlush(wh);

        ProductCategory prod = new ProductCategory();
        prod.setName("Cám Higro 01");
        prod.setNameKey("cam higro 01");
        prod.setWarehouse(wh);
        prod = productCategoryRepository.saveAndFlush(prod);

        InventoryItem item = new InventoryItem();
        item.setWarehouse(wh);
        item.setProduct(prod);
        item.setPrice(BigDecimal.valueOf(280000));
        item.setStock(BigDecimal.valueOf(100));
        item = inventoryRepository.saveAndFlush(item);

        mvc.perform(post(ASSISTANT_API)
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("worker@farm.test")
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_FARM_WORKER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Đổi giá cám Higro 01 thành 100 nghìn",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Tài khoản Công nhân không có quyền")));

        // Verify DB unchanged
        InventoryItem unchanged = inventoryRepository.findById(item.getId()).orElseThrow();
        assertEquals(280000.0, unchanged.getPrice().doubleValue(), 0.001);
    }

    @Test
    void testNavigationRouting_MoGhiNhatKy_RoutesToJournalNotBarns() throws Exception {
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Mở ghi nhật ký",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.navigateTo").value("/journal"))
                .andExpect(jsonPath("$.actionType").value("NAVIGATE_AND_PREFILL"));

        // Additional sidebar routes
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "Mở báo cáo"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.navigateTo").value("/reports"));

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "Mở việc hôm nay"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.navigateTo").value("/today-tasks"));

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "Mở khu nuôi và chuồng trại"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.navigateTo").value("/barns"));
    }

    private ResultActions confirmPendingAction(String stepJson) throws Exception {
        JsonNode pendingNode = mapper.readTree(stepJson).path("pendingAction");
        String actionId = pendingNode.path("actionId").asText();
        String actionToken = pendingNode.path("actionToken").asText();
        Map<String, Object> payload = mapper.convertValue(
                pendingNode.path("payload"),
                new com.fasterxml.jackson.core.type.TypeReference<>() {}
        );
        return mvc.perform(post(CONFIRM_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Xác nhận",
                        "actionId", actionId,
                        "actionToken", actionToken,
                        "pendingActionPayload", payload
                ))));
    }

    @Test
    void testUpdateBarnInfo_WithDiffAndDirectConfirmation() throws Exception {
        // 1. Pending Action Card with Old -> New diff (default autoExecute=false)
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Sửa sức chứa Nhà A1 thành 6000 con"
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.actionType").value("UPDATE_BARN_INFO"))
                .andExpect(jsonPath("$.pendingAction.actionId").isNotEmpty())
                .andExpect(jsonPath("$.pendingAction.actionToken").isNotEmpty())
                .andExpect(jsonPath("$.pendingAction.details['Sức chứa']").value("5.000 con → 6.000 con"));

        // 2. Even with "luôn nhé", autoExecute=false must STILL require two-step HMAC PendingActionCard
        String stepJson = mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Sửa sức chứa Nhà A1 thành 6000 con luôn nhé",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.actionType").value("UPDATE_BARN_INFO"))
                .andExpect(jsonPath("$.pendingAction.actionId").isNotEmpty())
                .andExpect(jsonPath("$.pendingAction.actionToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        confirmPendingAction(stepJson)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("UPDATE_BARN_INFO"));

        Barn updatedBarn = barnRepository.findById(barnA1.getId()).orElseThrow();
        assertEquals(6000, updatedBarn.getCapacity());
    }

    @Test
    void testUpdateFeedRecord_ModifiesDbAndCalculatesDelta() throws Exception {
        // First, log initial feed of 40 kg
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Ghi cám cho Nhà A1 40 kg",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true));

        // Now, update feed to 60 kg: even with "xác nhận luôn", autoExecute=false requires HMAC confirmation card first
        String stepJson = mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Sửa lượng cám Nhà A1 thành 60 kg xác nhận luôn",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.actionType").value("LOG_OR_UPDATE_FEED"))
                .andExpect(jsonPath("$.pendingAction.actionId").isNotEmpty())
                .andExpect(jsonPath("$.pendingAction.actionToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        confirmPendingAction(stepJson)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("LOG_OR_UPDATE_FEED"));

        List<FeedRecord> records = feedRepository.findAllByCycleIdOrderByRecordDateDescIdDesc(cycleA1.getId());
        assertFalse(records.isEmpty());
        assertEquals(60.0, records.get(0).getQuantityKg().doubleValue(), 0.001);
    }

    @Test
    void testUpdateMortalityAndHarvest_SyncsLiveCountAccurately() throws Exception {
        // Initial state: Flock has 2000, Barn has 2000
        assertEquals(2000, barnA1.getCurrentQuantity());

        // 1. Log mortality of 10 birds (even with "chốt luôn", autoExecute=false requires HMAC card + /confirm)
        String step1 = mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Nhà A1 chết 10 con chốt luôn",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.actionId").isNotEmpty())
                .andExpect(jsonPath("$.pendingAction.actionToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        confirmPendingAction(step1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true));

        Barn bAfterDeath = barnRepository.findById(barnA1.getId()).orElseThrow();
        assertEquals(1990, bAfterDeath.getCurrentQuantity());

        // 2. Update mortality from 10 to 15 birds
        String step2 = mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Sửa hao hụt Nhà A1 thành 15 con luôn nhé",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.actionId").isNotEmpty())
                .andExpect(jsonPath("$.pendingAction.actionToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        confirmPendingAction(step2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true));

        Barn bAfterUpdate = barnRepository.findById(barnA1.getId()).orElseThrow();
        assertEquals(1985, bAfterUpdate.getCurrentQuantity());

        // 3. Harvest 100 birds
        String step3 = mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Xuất bán 100 con ở Nhà A1 luôn nhé",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.actionId").isNotEmpty())
                .andExpect(jsonPath("$.pendingAction.actionToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        confirmPendingAction(step3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true));

        Barn bAfterHarvest = barnRepository.findById(barnA1.getId()).orElseThrow();
        assertEquals(1885, bAfterHarvest.getCurrentQuantity());

        // 4. Update harvest from 100 to 120 birds
        String step4 = mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Sửa xuất bán Nhà A1 thành 120 con luôn",
                        "autoExecute", false
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.pendingAction.actionId").isNotEmpty())
                .andExpect(jsonPath("$.pendingAction.actionToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        confirmPendingAction(step4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true));

        Barn bFinal = barnRepository.findById(barnA1.getId()).orElseThrow();
        assertEquals(1865, bFinal.getCurrentQuantity());
    }

    @Test
    void testHomophoneSpeechNormalization_HandlesSpellingVariants() throws Exception {
        // "nhật kí" normalized to "nhật ký" -> navigates to /journal
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "mở nhật kí"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.navigateTo").value("/journal"));

        // "hoá đơn" -> navigates to /purchases
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "mở hoá đơn"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.navigateTo").value("/purchases"));
    }

    @Test
    void testRetrainedVoicePhoneticAndRbacCapabilities() throws Exception {
        // 1. Phonetic normalizer: "cám số 1", "hi gơ rô 1", "nhà bê một", "cần mẫu", "hao hục"
        assertEquals(
                "Cho nhà B1 ăn 50 kg Higro 01",
                com.farmshift.backendFarmShift.service.VietnameseSpeechNormalizer.normalizeVietnameseCommand("Cho nhà bê một ăn hai bao cám số 1")
        );
        assertEquals(
                "cân mẫu nhà A1 được 1.5 kg",
                com.farmshift.backendFarmShift.service.VietnameseSpeechNormalizer.normalizeVietnameseCommand("cần mẫu nhà a 1 được 1 ký rưỡi")
        );
        assertEquals(
                "Ghi hao hụt nhà A2 3 con",
                com.farmshift.backendFarmShift.service.VietnameseSpeechNormalizer.normalizeVietnameseCommand("Ghi hao hục nhà a hai ba con")
        );

        // 2. Quick Modal Navigation commands ("quét hóa đơn ocr", "tạo phiếu xuất nội bộ", "mở phân công công việc")
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "Quét hóa đơn OCR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.navigateTo").value("/purchases"))
                .andExpect(jsonPath("$.uiCommand").value("OPEN_OCR_MODAL"));

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "Mở phân công công việc"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.navigateTo").value("/today-tasks"));

        // 3. RBAC enforcement: Worker blocked from TRANSFER_FLOCK, START_OR_CLOSE_CYCLE, and debt queries
        var workerAuth = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("worker@farm.test")
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_FARM_WORKER"));

        mvc.perform(post(ASSISTANT_API)
                .with(workerAuth)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "Chuyển 50 con gà từ Nhà A1 sang Nhà A2"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("không có quyền")));

        mvc.perform(post(ASSISTANT_API)
                .with(workerAuth)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "Kết thúc lứa nuôi tại Nhà A1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("không có quyền")));

        mvc.perform(post(ASSISTANT_API)
                .with(workerAuth)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "Kiểm tra công nợ nhà cung cấp hiện tại"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("không có quyền")));

        // 4. Expanded Vet Diagnosis for outlier symptoms ("Gà chán ăn")
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "Gà chán ăn"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("VET_DIAGNOSIS"))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Điện giải")));
    }

    @Test
    void testCompoundVoiceCommand_LogsFeedForMultipleBarnsInSingleTurn() throws Exception {
        long barnA2Id = id(postJson("/api/barns", Map.of("areaId", barnA1.getArea().getId(), "name", "Nhà A2", "capacity", 4000, "areaM2", 350)));
        long cycleA2Id = id(postJson("/api/barns/" + barnA2Id + "/cycles", Map.of("startDate", LocalDate.now().minusDays(5).toString())));
        id(postJson("/api/cycles/" + cycleA2Id + "/flocks", Map.of(
                "name", "Đàn gà Nhà A2",
                "programId", flockA1.getProgram().getId(),
                "gender", "MALE",
                "importDate", LocalDate.now().minusDays(5).toString(),
                "ageAtImport", 1,
                "quantity", 1500,
                "avgWeight", 0.04,
                "unitPrice", 11000,
                "sourceNote", "Dabaco"
        )));

        long feedsBefore = feedRepository.count();

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Ghi 40kg cám Nhà A1 và 50kg Nhà A2",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("COMPOUND_LOG_FEED"))
                .andExpect(jsonPath("$.actionSummary.items").isArray())
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Nhà A1")))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Nhà A2")));

        assertEquals(feedsBefore + 2, feedRepository.count());
    }

    @Test
    void testCompoundCommand_ExceedingTotalStock_ReturnsMsg27AndRollsBack() throws Exception {
        long barnA2Id = id(postJson("/api/barns", Map.of("areaId", barnA1.getArea().getId(), "name", "Nhà A2", "capacity", 4000, "areaM2", 350)));
        long cycleA2Id = id(postJson("/api/barns/" + barnA2Id + "/cycles", Map.of("startDate", LocalDate.now().minusDays(5).toString())));
        id(postJson("/api/cycles/" + cycleA2Id + "/flocks", Map.of(
                "name", "Đàn gà Nhà A2",
                "programId", flockA1.getProgram().getId(),
                "gender", "MALE",
                "importDate", LocalDate.now().minusDays(5).toString(),
                "ageAtImport", 1,
                "quantity", 1500,
                "avgWeight", 0.04,
                "unitPrice", 11000,
                "sourceNote", "Dabaco"
        )));

        WarehouseCategory wh = new WarehouseCategory(); wh.setName("Kho Cám Test"); wh.setNameKey("kho cam test"); wh = warehouseCategoryRepository.saveAndFlush(wh);
        ProductCategory prod = new ProductCategory(); prod.setName("Cám Higro 01"); prod.setNameKey("cam higro 01"); prod.setWarehouse(wh); prod = productCategoryRepository.saveAndFlush(prod);
        InventoryItem item = new InventoryItem();
        item.setWarehouse(wh);
        item.setProduct(prod);
        item.setPrice(BigDecimal.valueOf(310000));
        item.setStock(BigDecimal.ONE);
        inventoryRepository.saveAndFlush(item);

        long feedsBefore = feedRepository.count();

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Ghi 40kg cám Higro 01 Nhà A1 và 50kg Nhà A2",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.actionType").value("STOCK_INSUFFICIENT"))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Tồn kho khả dụng không đủ")));

        assertEquals(feedsBefore, feedRepository.count());
    }

    @Test
    void testInternalStockDisposalCommand_GeneratesPendingConfirmationCard() throws Exception {
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Xuất hủy 2 bao cám Higro 01"
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.actionType").value("INTERNAL_STOCK_VOUCHER"))
                .andExpect(jsonPath("$.pendingAction.details.['Loại phiếu']", org.hamcrest.Matchers.containsString("Xuất hủy")))
                .andExpect(jsonPath("$.pendingAction.details.['Tồn kho sau thao tác']").exists());
    }

    @Test
    void testBatchPriceInquiry_OwnerSeesWeightedAverageAndBatches_WorkerSeesQuantitiesOnly() throws Exception {
        WarehouseCategory wh = new WarehouseCategory(); wh.setName("Kho Cám Lô"); wh.setNameKey("kho cam lo"); wh = warehouseCategoryRepository.saveAndFlush(wh);
        ProductCategory prod = new ProductCategory(); prod.setName("Cám Higro 01"); prod.setNameKey("cam higro 01"); prod.setWarehouse(wh); prod = productCategoryRepository.saveAndFlush(prod);

        InventoryItem lot1 = new InventoryItem();
        lot1.setWarehouse(wh);
        lot1.setProduct(prod);
        lot1.setPrice(BigDecimal.valueOf(310000));
        lot1.setStock(BigDecimal.valueOf(20));
        inventoryRepository.saveAndFlush(lot1);

        InventoryItem lot2 = new InventoryItem();
        lot2.setWarehouse(wh);
        lot2.setProduct(prod);
        lot2.setPrice(BigDecimal.valueOf(330000));
        lot2.setStock(BigDecimal.valueOf(30));
        inventoryRepository.saveAndFlush(lot2);

        // 1. Owner query -> Sees weighted average price and lot prices
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Trong kho còn bao nhiêu bao cám Higro 01, chi tiết từng đợt giá nhập?"
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("QUERY_STOCK_BATCH"))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Giá TB")))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("VNĐ")))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("#")));

        // 2. Worker query -> Sees lot codes and quantities but NO price/currency
        org.springframework.test.web.servlet.request.RequestPostProcessor workerAuth =
                org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("worker@farm.test")
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_FARM_WORKER"));

        String workerResponse = mvc.perform(post(ASSISTANT_API)
                .with(workerAuth)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Trong kho còn bao nhiêu bao cám Higro 01, chi tiết từng đợt giá nhập?"
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionType").value("QUERY_STOCK_BATCH"))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("#")))
                .andReturn().getResponse().getContentAsString();

        assertFalse(workerResponse.contains("VNĐ"), "Worker must not see VNĐ currency in batch price table");
        assertFalse(workerResponse.contains("310,000"), "Worker must not see lot unit prices");
        assertFalse(workerResponse.contains("330,000"), "Worker must not see lot unit prices");
    }

    @Test
    void testRateLimiter_ExceedingThreshold_Returns429Gracefully() throws Exception {
        String testUser = "spammer@farm.test";
        org.springframework.test.web.servlet.request.RequestPostProcessor spammerAuth =
                org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(testUser)
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_FARM_WORKER"));

        // Fire 30 requests to consume all chat quota
        for (int i = 0; i < 30; i++) {
            mvc.perform(post(ASSISTANT_API)
                    .with(spammerAuth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(Map.of("message", "Chào bạn"))))
                    .andExpect(status().isOk());
        }

        // 31st request should be rejected with HTTP 429
        mvc.perform(post(ASSISTANT_API)
                .with(spammerAuth)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", "Chào bạn"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.actionType").value("RATE_LIMIT_EXCEEDED"))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Quá nhiều yêu cầu")));
    }

    @Test
    void testInternalStockTransferCommand_GeneratesPendingConfirmationCard_AndExecutesOnConfirm() throws Exception {
        WarehouseCategory whSource = new WarehouseCategory(); whSource.setName("Kho Cám Chuyển"); whSource.setNameKey("kho cam chuyen"); whSource = warehouseCategoryRepository.saveAndFlush(whSource);
        WarehouseCategory whTarget = new WarehouseCategory(); whTarget.setName("Kho Khu B Chuyển"); whTarget.setNameKey("kho khu b chuyen"); whTarget = warehouseCategoryRepository.saveAndFlush(whTarget);
        ProductCategory prod = new ProductCategory(); prod.setName("Cám Higro 02"); prod.setNameKey("cam higro 02"); prod.setWarehouse(whSource); prod = productCategoryRepository.saveAndFlush(prod);

        InventoryItem item = new InventoryItem();
        item.setWarehouse(whSource);
        item.setProduct(prod);
        item.setPrice(BigDecimal.valueOf(320000));
        item.setStock(BigDecimal.valueOf(100));
        inventoryRepository.saveAndFlush(item);

        // 1. Initial command returns PendingActionCard
        String resJson = mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Chuyển 10 bao cám Higro 02 từ Kho cám sang Kho Khu B"
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.actionType").value("INTERNAL_STOCK_VOUCHER"))
                .andReturn().getResponse().getContentAsString();

        JsonNode root = mapper.readTree(resJson);
        JsonNode pendingPayload = root.path("pendingAction").path("payload");
        assertNotNull(pendingPayload);

        // 2. Explicit confirmation executes the voucher
        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "confirmAction", true,
                        "pendingActionPayload", mapper.convertValue(pendingPayload, Map.class)
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("INTERNAL_STOCK_VOUCHER"))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Đã tạo thành công phiếu")));
    }

    @Test
    void testCompoundLossCommand_LogsMortalityForMultipleBarns() throws Exception {
        long barnA2Id = id(postJson("/api/barns", Map.of("areaId", barnA1.getArea().getId(), "name", "Nhà A2", "capacity", 4000, "areaM2", 350)));
        long cycleA2Id = id(postJson("/api/barns/" + barnA2Id + "/cycles", Map.of("startDate", LocalDate.now().minusDays(5).toString())));
        id(postJson("/api/cycles/" + cycleA2Id + "/flocks", Map.of(
                "name", "Đàn gà Nhà A2",
                "programId", flockA1.getProgram().getId(),
                "gender", "MALE",
                "importDate", LocalDate.now().minusDays(5).toString(),
                "ageAtImport", 1,
                "quantity", 1500,
                "avgWeight", 0.04,
                "unitPrice", 11000,
                "sourceNote", "Dabaco"
        )));

        mvc.perform(post(ASSISTANT_API)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Hôm nay Nhà A1 chết 2 con, Nhà A2 chết 3 con",
                        "autoExecute", true
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.actionType").value("COMPOUND_LOG_MORTALITY"))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Nhà A1 (2 con)")))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("Nhà A2 (3 con)")));

        Barn updatedA1 = barnRepository.findById(barnA1.getId()).orElseThrow();
        Barn updatedA2 = barnRepository.findById(barnA2Id).orElseThrow();
        assertEquals(1998, updatedA1.getCurrentQuantity());
        assertEquals(1497, updatedA2.getCurrentQuantity());
    }

    @Test
    void testWorkerRoleBlockedFromInternalStockDisposalOrOpeningImport() throws Exception {
        org.springframework.test.web.servlet.request.RequestPostProcessor workerAuth =
                org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("worker@farm.test")
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_FARM_WORKER"));

        mvc.perform(post(ASSISTANT_API)
                .with(workerAuth)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "message", "Xuất hủy 2 bao cám Higro 01"
                ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(false))
                .andExpect(jsonPath("$.reply", org.hamcrest.Matchers.containsString("không có quyền")));
    }
}
