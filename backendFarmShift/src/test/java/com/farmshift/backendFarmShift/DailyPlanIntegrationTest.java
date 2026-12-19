package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.repository.InventoryItemRepository;
import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Phiếu việc hằng ngày: định mức 1 con × số con còn lại → lượng cả chuồng; xác nhận thì trừ kho và ghi chi phí; hoàn tác thì hoàn lại.
 * Chuồng có 2 đàn 11 ngày tuổi: trống 1.000 con, mái 1.500 con.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@WithMockUser(username = "owner@farm.test", authorities = "ROLE_FARM_OWNER")
class DailyPlanIntegrationTest {
    private static final LocalDate TODAY = LocalDate.now(java.time.ZoneId.of("Asia/Bangkok"));
    private static final LocalDate START = TODAY.minusDays(10);
    @Autowired com.farmshift.backendFarmShift.service.FlockService flockService;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired InventoryItemRepository inventory;
    @Autowired com.farmshift.backendFarmShift.repository.AccountRepository accounts;
    @Autowired com.farmshift.backendFarmShift.repository.RoleRepository roles;
    @Autowired com.farmshift.backendFarmShift.repository.WarehouseCategoryRepository warehouses;
    @Autowired com.farmshift.backendFarmShift.repository.MeasurementUnitRepository units;

    long feedItem, vaccineItem, medicineItem, bagUnit, vialUnit, plainUnit, plainItem, programId, barnId, cycleId, maleFlock, femaleFlock;

    @BeforeEach
    void setUp() throws Exception {
        long area = id(send(post("/api/farm-areas"), Map.of("name", "Khu phiếu việc")));
        long feedStore = warehouses.findAllByArea_Id(area).stream().filter(w -> "FEED".equals(w.getKind())).findFirst().orElseThrow().getId();
        long drugStore = warehouses.findAllByArea_Id(area).stream().filter(w -> "MEDICINE".equals(w.getKind())).findFirst().orElseThrow().getId();
        bagUnit = id(send(post("/api/measurement-units"), Map.of("code", "BAO25T", "name", "Bao 25kg test", "contentQuantity", 25, "contentUnit", "KG")));
        vialUnit = id(send(post("/api/measurement-units"), Map.of("code", "LO1000T", "name", "Lọ 1000 liều test", "contentQuantity", 1000, "contentUnit", "DOSE")));
        long packUnit = id(send(post("/api/measurement-units"), Map.of("code", "GOI1T", "name", "Gói 1kg test", "contentQuantity", 1, "contentUnit", "KG")));
        plainUnit = id(send(post("/api/measurement-units"), Map.of("code", "THUNGT", "name", "Thùng test")));
        feedItem = id(send(post("/api/inventory-items"), Map.of("warehouseId", feedStore, "name", "Higro 02 test", "unitId", bagUnit, "price", 335000)));
        vaccineItem = id(send(post("/api/inventory-items"), Map.of("warehouseId", drugStore, "name", "Lasota test", "unitId", vialUnit, "price", 42000)));
        medicineItem = id(send(post("/api/inventory-items"), Map.of("warehouseId", drugStore, "name", "Men tiêu hóa test", "unitId", packUnit, "price", 85000)));
        plainItem = id(send(post("/api/inventory-items"), Map.of("warehouseId", feedStore, "name", "Cám không quy cách", "unitId", plainUnit, "price", 1000)));
        stock(feedItem, "100");
        stock(vaccineItem, "1");
        stock(medicineItem, "1");

        programId = id(send(post("/api/farming-programs"), program(feedItem)));
        barnId = id(send(post("/api/barns"), Map.of("areaId", area, "name", "Chuồng 1", "capacity", 50000, "areaM2", 1000)));
        cycleId = id(send(post("/api/barns/" + barnId + "/cycles"), Map.of("startDate", START.toString())));
        maleFlock = importFlock("Trống", "MALE", 1000);
        femaleFlock = importFlock("Mái", "FEMALE", 1500);
    }

    // ---------------------------------------------------------------- helpers

    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)));
    }

    private long id(ResultActions result) throws Exception {
        JsonNode body = mapper.readTree(result.andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString());
        return body.path("data").path("id").asLong();
    }

    private void stock(long itemId, String quantity) {
        var item = inventory.findById(itemId).orElseThrow();
        item.setStock(new BigDecimal(quantity));
        inventory.saveAndFlush(item);
    }

    private BigDecimal stockOf(long itemId) {
        return inventory.findById(itemId).orElseThrow().getStock();
    }

    private Map<String, Object> program(long feed) {
        Map<String, Object> feedStep = new HashMap<>(Map.of("category", "FEED", "name", "Cám choai", "dayFrom", 1, "dayTo", 90,
                "quantity", 80, "mealsPerDay", 4));
        feedStep.put("inventoryItemId", feed);
        return Map.of("name", "Gà Mía phiếu việc", "breed", "Gà Mía", "durationDays", 90, "steps", List.of(feedStep,
                Map.of("category", "VACCINE", "name", "Lasota lần 2", "dayFrom", 11, "dayTo", 11, "method", "EYE_NOSE",
                        "quantity", 1, "unit", "liều/con", "inventoryItemId", vaccineItem),
                Map.of("category", "MEDICINE", "name", "Men tiêu hóa", "dayFrom", 10, "dayTo", 12, "method", "MIX_FEED",
                        "quantity", 2, "unit", "g/kg cám", "inventoryItemId", medicineItem),
                Map.of("category", "TEMPERATURE", "name", "Úm tuần 2", "dayFrom", 8, "dayTo", 14, "tempMin", 29, "tempMax", 31)));
    }

    private long importFlock(String name, String gender, int quantity) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("name", name, "programId", programId, "gender", gender, "importDate", START.toString(),
                "ageAtImport", 1, "quantity", quantity, "avgWeight", 0.04, "unitPrice", 11000));
        return HistoricalFlockImports.onDate(flockService, START, () -> id(send(post("/api/cycles/" + cycleId + "/flocks"), body)));
    }

    private long workerAccount(String email) {
        var role = roles.findByName("ROLE_FARM_WORKER").orElseGet(() -> roles.save(new com.farmshift.backendFarmShift.entity.Role(null, "ROLE_FARM_WORKER", "Công nhân")));
        var account = new com.farmshift.backendFarmShift.entity.Account();
        account.setEmail(email);
        account.setPassword("x");
        account.setFullName(email);
        account.setRole(role);
        account.setIsActive(true);
        var saved = accounts.saveAndFlush(account);
        return saved.getId();
    }

    private String plan() { return "/api/cycles/" + cycleId + "/daily-plan"; }

    private ResultActions confirm(String key, Object actual, String note) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("date", TODAY.toString());
        body.put("taskKey", key);
        if (actual != null) body.put("actualQuantity", actual);
        if (note != null) body.put("note", note);
        return send(post(plan() + "/tasks"), body);
    }

    private String feedKey(int meal) { return "FEED:I" + feedItem + ":M" + meal; }

    // ---------------------------------------------------------------- tests

    @Test
    void completedFeedCannotBeUndoneEvenAfterDeletingTheEmptyLot() throws Exception {
        stock(feedItem, "2");
        confirm(feedKey(1), null, null).andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertEquals(0, stockOf(feedItem).signum());
        mvc.perform(delete("/api/inventory-items/" + feedItem)).andExpect(status().isOk());
        mvc.perform(delete(plan() + "/tasks").param("date", TODAY.toString()).param("taskKey", feedKey(1)))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("DAILY_TASK_UNDO_FORBIDDEN"));
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("0");
    }

    @Test
    void futureSchedulesAreVisibleButCannotBeConfirmedAndDoNotChangeStock() throws Exception {
        LocalDate future = TODAY.plusDays(3);
        BigDecimal before = stockOf(feedItem);
        mvc.perform(get("/api/daily-plan").param("date", future.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].date").value(future.toString()))
            .andExpect(jsonPath("$.data[0].tasks[?(@.category == 'FEED')].key").value(hasSize(4)));
        mvc.perform(get(plan()).param("date", future.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.flocks[0].ageDays").value(14));
        send(post(plan() + "/tasks"), Map.of("date", future.toString(), "taskKey", feedKey(1)))
            .andExpect(status().isBadRequest());
        send(post("/api/cycles/" + cycleId + "/routine-tasks"), Map.of("date", future.toString(), "taskCode", "CLEAN"))
            .andExpect(status().isBadRequest());
        org.junit.jupiter.api.Assertions.assertEquals(0, before.compareTo(stockOf(feedItem)));
    }

    @Test
    void multipliesThePerBirdProgramByTheBirdsLeftInTheBarn() throws Exception {
        // 80 g x 2.500 birds = 200 kg a day, 4 meals of 50 kg = 2 bags of 25 kg.
        mvc.perform(get(plan()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.headcount").value(2500))
            .andExpect(jsonPath("$.data.flocks.length()").value(2))
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'FEED')].key").value(contains(feedKey(1), feedKey(2), feedKey(3), feedKey(4))))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].plannedQuantity").value(50.0))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].plannedStock").value(2.0))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].stockUnit").value("Bao 25kg test"))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].doseText").value("80 g/con/ngày"))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].shares[*].plannedQuantity").value(contains(20.0, 30.0)))
            // Vaccine: 1 dose x 2.500 birds = 3 vials once opened; only 1 vial in stock.
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'VACCINE')].plannedQuantity").value(2500.0))
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'VACCINE')].plannedStock").value(3.0))
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'VACCINE')].stockEnough").value(false))
            // Medicine: 2 g per kg of the 200 kg of feed = 400 g = 0,4 pack of 1 kg.
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'MEDICINE')].plannedQuantity").value(400.0))
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'MEDICINE')].plannedStock").value(0.4))
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'TEMPERATURE')].tempMin").value(29))
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'WORK')]").isEmpty())
            .andExpect(jsonPath("$.data.warnings", hasItem(containsString("Kho chỉ còn 1 Lọ 1000 liều test Lasota test"))));

        mvc.perform(get("/api/daily-plan")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data[?(@.cycleId == " + cycleId + ")].barnName").value("Chuồng 1"));
    }

    @Test
    void plannedCostUsesOnlyTheAreaWarehousePrice() throws Exception {
        // Meal 1 = 50 kg = 2 bags; only one warehouse holds the feed at 335.000 a bag.
        mvc.perform(get(plan()))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].averagePrice").value(contains(335000.0)))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].plannedCost").value(contains(670000)))
            .andExpect(jsonPath("$.data.plannedCost").isNumber());

        // Another warehouse must not change the price for this area.
        long otherStore = id(send(post("/api/warehouse-categories"), Map.of("name", "Kho cám 2 test")));
        long otherLot = id(send(post("/api/inventory-items"), Map.of("warehouseId", otherStore, "name", "Higro 02 test", "unitId", bagUnit, "price", 365000)));
        stock(otherLot, "100");
        mvc.perform(get(plan()))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].averagePrice").value(contains(335000.0)))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].plannedCost").value(contains(670000)));

        mvc.perform(get(plan()).with(user("worker@farm.test").authorities(() -> "ROLE_FARM_WORKER")))
            .andExpect(jsonPath("$.data.plannedCost").doesNotExist());
    }

    @Test
    void mealsAreSpreadOverTwelveHoursFromTheFirstMealTime() throws Exception {
        // 4 meals: every 3 hours from the default 07:00.
        mvc.perform(get(plan()))
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'FEED')].time").value(contains("07:00", "10:00", "13:00", "16:00")))
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'VACCINE')].time").value(contains((Object) null)));

        send(put("/api/farm/meal-schedule"), Map.of("firstMealTime", "06:30"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("FARM_NOT_SET"));
        send(put("/api/farm"), Map.of("name", "Trại test", "owner", "Chủ trại", "phone", "0912345678")).andExpect(status().isOk());
        send(put("/api/farm/meal-schedule"), Map.of("firstMealTime", "11:00"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("MEAL_TIME_RANGE"));
        send(put("/api/farm/meal-schedule"), Map.of("firstMealTime", "06:30")).andExpect(status().isOk());
        mvc.perform(get(plan()))
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'FEED')].time").value(contains("06:30", "09:30", "12:30", "15:30")));
        mvc.perform(put("/api/farm/meal-schedule").with(user("worker@farm.test").authorities(() -> "ROLE_FARM_WORKER"))
            .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"firstMealTime\":\"07:00\"}"))
            .andExpect(status().isForbidden());

        org.junit.jupiter.api.Assertions.assertEquals("07:00", com.farmshift.backendFarmShift.service.FarmService.mealTime(java.time.LocalTime.of(7, 0), 1, 3).toString());
        org.junit.jupiter.api.Assertions.assertEquals("11:00", com.farmshift.backendFarmShift.service.FarmService.mealTime(java.time.LocalTime.of(7, 0), 2, 3).toString());
        org.junit.jupiter.api.Assertions.assertEquals("15:00", com.farmshift.backendFarmShift.service.FarmService.mealTime(java.time.LocalTime.of(7, 0), 3, 3).toString());
    }

    @Test
    void confirmingAMealTakesTheFeedOutOfStockAndBooksItsCost() throws Exception {
        confirm(feedKey(1), null, null).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.doneCount").value(1))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].done.actualQuantity").value(50.0))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].done.stockQuantity").value(2.0))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].done.cost").value(670000));
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("98");
        // 335.000 đ per 25 kg bag = 13.400 đ/kg in the feed journal and the cycle's feed cost.
        mvc.perform(get("/api/cycles/" + cycleId))
            .andExpect(jsonPath("$.data.feedRecords[0].quantity").value(50.0))
            .andExpect(jsonPath("$.data.feedRecords[0].unitPrice").value(13400.0))
            .andExpect(jsonPath("$.data.finance.feedCost").value(670000));

        confirm(feedKey(1), null, null).andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("DAILY_TASK_ALREADY_DONE"));
        confirm("FEED:I" + feedItem + ":M9", null, null).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("DAILY_TASK_NOT_FOUND"));
    }

    @Test
    void feedingDifferentFromThePlanNeedsAReason() throws Exception {
        confirm(feedKey(2), 40, null).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("DAILY_TASK_NOTE_REQUIRED"))
            .andExpect(jsonPath("$.message").value(containsString("-20%")));
        // Within 10% of the plan no reason is needed.
        confirm(feedKey(3), 47, null).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(3) + "')].done.deviated").value(false));
        confirm(feedKey(2), 40, "Gà bỏ ăn do nóng").andExpect(status().isOk())
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(2) + "')].done.deviated").value(true))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(2) + "')].done.stockQuantity").value(2.0))
            .andExpect(jsonPath("$.data.openedFeeds[0].remainingKg").value(13.0));
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("96");
    }

    @Test
    void vaccinesUseWholeVialsAndAreBookedAsMedicineCost() throws Exception {
        String key = "VACCINE:I" + vaccineItem;
        confirm(key, null, null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("STOCK_NOT_ENOUGH"))
            .andExpect(jsonPath("$.message").value(containsString("cần 3")));
        stock(vaccineItem, "5");
        confirm(key, null, null).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + key + "')].done.stockQuantity").value(3.0))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + key + "')].done.cost").value(126000));
        org.assertj.core.api.Assertions.assertThat(stockOf(vaccineItem)).isEqualByComparingTo("2");
        mvc.perform(get("/api/cycles/" + cycleId))
            .andExpect(jsonPath("$.data.finance.expenses.MEDICINE").value(126000));
    }

    @Test
    void lossesDuringTheDayShrinkTheMealsStillToCome() throws Exception {
        confirm(feedKey(1), null, null).andExpect(status().isOk());
        send(post("/api/flocks/" + femaleFlock + "/losses"), Map.of("type", "DEATH", "movementDate", TODAY.toString(), "quantity", 500))
            .andExpect(status().isCreated());
        // 2.000 birds left: 80 g x 2.000 / 4 meals = 40 kg; the meal already given keeps its 50 kg.
        mvc.perform(get(plan()))
            .andExpect(jsonPath("$.data.headcount").value(2000))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].plannedQuantity").value(50.0))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].plannedStock").value(2.0))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].done.actualQuantity").value(50.0))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(2) + "')].plannedQuantity").value(40.0));
        // Yesterday still counts the birds alive at the end of that day.
        mvc.perform(get(plan()).param("date", TODAY.minusDays(1).toString()))
            .andExpect(jsonPath("$.data.headcount").value(2500));
    }

    @Test
    void completedMealKeepsItsSavedPlanActualCostAndStockAfterLossAndPriceChange() throws Exception {
        confirm(feedKey(1), 45, "Thực tế cữ 1").andExpect(status().isOk());
        var lot = inventory.findById(feedItem).orElseThrow();
        lot.setPrice(new BigDecimal("900000"));
        inventory.saveAndFlush(lot);
        send(post("/api/flocks/" + femaleFlock + "/losses"), Map.of("type", "DEATH", "movementDate", TODAY.toString(), "quantity", 500))
                .andExpect(status().isCreated());
        mvc.perform(get(plan())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].plannedQuantity").value(50.0))
                .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].done.actualQuantity").value(45.0))
                .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].plannedCost").value(603000))
                .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].done.cost").value(603000))
                .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(2) + "')].plannedQuantity").value(40.0))
                .andExpect(jsonPath("$.data.openedFeeds[0].remainingKg").value(5.0));
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("98");
        mvc.perform(get("/api/cycles/" + cycleId))
                .andExpect(jsonPath("$.data.feedRecords.length()").value(1))
                .andExpect(jsonPath("$.data.feedRecords[0].quantity").value(45.0))
                .andExpect(jsonPath("$.data.finance.feedCost").value(603000));
        confirm(feedKey(1), null, null).andExpect(status().isConflict());
    }

    @Test
    void undoIsRejectedWithoutReturningStockOrRemovingBookedCost() throws Exception {
        confirm(feedKey(1), null, null).andExpect(status().isOk());
        long recordId = mapper.readTree(mvc.perform(get("/api/cycles/" + cycleId)).andReturn().getResponse().getContentAsString())
                .path("data").path("feedRecords").get(0).path("id").asLong();
        mvc.perform(delete("/api/cycles/" + cycleId + "/feed-records/" + recordId))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("RECORD_FROM_DAILY_PLAN"));

        mvc.perform(delete(plan() + "/tasks").param("date", TODAY.toString()).param("taskKey", feedKey(1)))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("DAILY_TASK_UNDO_FORBIDDEN"));
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("98");
        mvc.perform(get("/api/cycles/" + cycleId))
            .andExpect(jsonPath("$.data.feedRecords.length()").value(1))
            .andExpect(jsonPath("$.data.finance.feedCost").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    @Test
    void workersConfirmWithoutSeeingMoneyButCannotUndoCompletedTasks() throws Exception {
        var worker = user("worker@farm.test").authorities(() -> "ROLE_FARM_WORKER");
        var other = user("other@farm.test").authorities(() -> "ROLE_FARM_WORKER");
        var accountant = user("ketoan@farm.test").authorities(() -> "ROLE_ACCOUNTANT");
        // Workers only work in the barns they are assigned to.
        send(put("/api/barns/" + barnId + "/workers"), Map.of("workerIds", List.of(workerAccount("worker@farm.test"), workerAccount("other@farm.test"))))
            .andExpect(status().isOk());
        String medicine = "MEDICINE:I" + medicineItem;
        mvc.perform(post(plan() + "/tasks").with(worker).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("date", TODAY.toString(), "taskKey", medicine))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + medicine + "')].done.doneBy").value("worker@farm.test"))
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + medicine + "')].done.cost").value(contains(nullValue())))
            .andExpect(jsonPath("$.data.doneCost").doesNotExist());
        org.assertj.core.api.Assertions.assertThat(stockOf(medicineItem)).isEqualByComparingTo("0.6");

        mvc.perform(delete(plan() + "/tasks").with(other).param("date", TODAY.toString()).param("taskKey", medicine))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("DAILY_TASK_UNDO_FORBIDDEN"));
        mvc.perform(post(plan() + "/tasks").with(accountant).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("date", TODAY.toString(), "taskKey", "TEMPERATURE:Núm tuần 2"))))
            .andExpect(status().isForbidden());
        mvc.perform(get(plan()).with(accountant)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.tasks[?(@.key == '" + medicine + "')].done.cost").value(34000));
        mvc.perform(delete(plan() + "/tasks").with(worker).param("date", TODAY.toString()).param("taskKey", medicine))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("DAILY_TASK_UNDO_FORBIDDEN"));
        org.assertj.core.api.Assertions.assertThat(stockOf(medicineItem)).isEqualByComparingTo("0.6");
    }

    @Test
    void temperatureIsASimpleCheckmark() throws Exception {
        confirm("TEMPERATURE:Núm tuần 2", null, "31 độ lúc trưa").andExpect(status().isOk())
            .andExpect(jsonPath("$.data.tasks[?(@.category == 'TEMPERATURE')].done.actualQuantity").value(contains(nullValue())))
            .andExpect(jsonPath("$.data.doneCount").value(1));
    }

    @Test
    void programStepsOnlyLinkStockItemsThatCanBeConverted() throws Exception {
        Map<String, Object> noContent = new HashMap<>(program(plainItem));
        noContent.put("name", "Không quy cách");
        send(post("/api/farming-programs"), noContent).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("PROGRAM_ITEM_NO_CONTENT"));
        Map<String, Object> mismatch = new HashMap<>(program(vaccineItem));
        mismatch.put("name", "Sai đơn vị");
        send(post("/api/farming-programs"), mismatch).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("PROGRAM_ITEM_UNIT_MISMATCH"));

        mvc.perform(get("/api/farming-programs/" + programId))
            .andExpect(jsonPath("$.data.steps[?(@.category == 'FEED')].inventoryItemName").value("Higro 02 test"))
            .andExpect(jsonPath("$.data.steps[?(@.category == 'FEED')].inventoryUnitName").value("Bao 25kg test"));
        stock(feedItem, "0");
        mvc.perform(delete("/api/inventory-items/" + feedItem)).andExpect(status().isOk());
        mvc.perform(get("/api/farming-programs/" + programId))
            .andExpect(jsonPath("$.data.steps[?(@.category == 'FEED')].inventoryItemName").value("Higro 02 test"));
        // A pack size cannot change while the unit still has stock (it would change what the stock means).
        send(put("/api/measurement-units/" + vialUnit), Map.of("code", "LO1000T", "name", "Lọ 1000 liều test", "contentQuantity", 500, "contentUnit", "DOSE"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("UNIT_CONTENT_IN_USE"));
        mvc.perform(get("/api/inventory-items"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data[?(@.id == " + feedItem + ")]").isEmpty());
    }
    @Test
    void unlinkedFeedUsesAreaWarehouseAndConverts57KgTo228Bags() throws Exception {
        long workerId = workerAccount("auto.feed@farm.test");
        send(put("/api/barns/" + barnId + "/workers"), Map.of("workerIds", List.of(workerId))).andExpect(status().isOk());
        send(put("/api/farming-programs/" + programId), Map.of("name", "Gà Mía phiếu việc", "breed", "Gà Mía", "durationDays", 90,
                "steps", List.of(Map.of("category", "FEED", "name", "Higro 02 test", "dayFrom", 1, "dayTo", 90, "quantity", 80, "mealsPerDay", 4))))
                .andExpect(status().isOk());
        String key = "FEED:Nhigro 02 test:M1";
        mvc.perform(get(plan())).andExpect(jsonPath("$.data.tasks[0].inventoryItemId").value((int) feedItem))
                .andExpect(jsonPath("$.data.warnings").isEmpty());
        confirm(key, 57, "Lượng thực tế cho ăn").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tasks[0].done.stockQuantity").value(3.0))
                .andExpect(jsonPath("$.data.openedFeeds[0].remainingKg").value(18.0));
        // 57 kg -> open 3 whole bags (75 kg), 97 left in warehouse, 18 kg remaining opened at the barn.
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("97");
        // Undo is rejected and the opened balance remains unchanged.
        send(put("/api/warehouse-categories/" + inventory.findById(feedItem).orElseThrow().getWarehouse().getId() + "/workers"), Map.of("workerIds", List.of()))
                .andExpect(status().isOk());
        mvc.perform(delete(plan() + "/tasks").param("date", TODAY.toString()).param("taskKey", key)).andExpect(status().isConflict());
        mvc.perform(get(plan())).andExpect(jsonPath("$.data.openedFeeds[0].remainingKg").value(18.0));
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("97");
    }

    @Test
    void consumesMultipleReceiptLotsAndRejectsUndoWithoutReturningEitherLot() throws Exception {
        long workerId = workerAccount("lots.feed@farm.test");
        send(put("/api/barns/" + barnId + "/workers"), Map.of("workerIds", List.of(workerId))).andExpect(status().isOk());
        stock(feedItem, "1");
        var original = inventory.findById(feedItem).orElseThrow();
        var lot = new com.farmshift.backendFarmShift.entity.InventoryItem();
        lot.setWarehouse(original.getWarehouse()); lot.setProduct(original.getProduct()); lot.setUnit(original.getUnit());
        lot.setPrice(new BigDecimal("400000")); lot.setStock(new BigDecimal("3"));
        long secondLot = inventory.saveAndFlush(lot).getId();
        confirm(feedKey(1), null, null).andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("0");
        org.assertj.core.api.Assertions.assertThat(stockOf(secondLot)).isEqualByComparingTo("2");
        mvc.perform(delete(plan() + "/tasks").param("date", TODAY.toString()).param("taskKey", feedKey(1))).andExpect(status().isConflict());
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("0");
        org.assertj.core.api.Assertions.assertThat(stockOf(secondLot)).isEqualByComparingTo("2");
    }

    @Test
    void barnWorkerCanUseAreaStockWithoutSeparateWarehouseAssignment() throws Exception {
        long workerId = workerAccount("restricted.feed@farm.test");
        send(put("/api/barns/" + barnId + "/workers"), Map.of("workerIds", List.of(workerId))).andExpect(status().isOk());
        send(put("/api/warehouse-categories/" + inventory.findById(feedItem).orElseThrow().getWarehouse().getId() + "/workers"), Map.of("workerIds", List.of()))
                .andExpect(status().isOk());
        mvc.perform(post(plan() + "/tasks").with(user("restricted.feed@farm.test").authorities(() -> "ROLE_FARM_WORKER"))
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("date", TODAY.toString(), "taskKey", feedKey(1)))))
                .andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("98");
    }

    @Test
    void fractionalFeedQuantitiesAreNotRoundedDownToZeroBags() throws Exception {
        confirm(feedKey(1), new BigDecimal("0.001"), "Thử lượng nhỏ").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].done.stockQuantity").value(1.0))
                .andExpect(jsonPath("$.data.openedFeeds[0].remainingKg").value(24.999));
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("99");
    }

    @Test
    void usesOpenedBagBeforeOpeningWarehouseAndBlocksAllUndo() throws Exception {
        long workerId = workerAccount("opened.worker@farm.test");
        send(put("/api/barns/" + barnId + "/workers"), Map.of("workerIds", List.of(workerId))).andExpect(status().isOk());
        var worker = user("opened.worker@farm.test").authorities(() -> "ROLE_FARM_WORKER");

        // Meal 1 uses 40 kg -> opens 2 whole bags (50 kg), leaves 10 kg opened at barn.
        confirm(feedKey(1), 40, "Ăn ít cữ 1").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(1) + "')].done.stockQuantity").value(2.0))
                .andExpect(jsonPath("$.data.openedFeeds[0].remainingKg").value(10.0));
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("98");

        // Meal 2 uses 5 kg -> fully served from the 10 kg opened at barn, 0 bags deducted from warehouse!
        confirm(feedKey(2), 5, "Ăn ít cữ 2").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tasks[?(@.key == '" + feedKey(2) + "')].done.stockQuantity").value(0.0))
                .andExpect(jsonPath("$.data.openedFeeds[0].remainingKg").value(5.0));
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("98");

        // Worker sees openedFeeds remainingKg but never remainingValue.
        mvc.perform(get(plan()).with(worker)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.openedFeeds[0].remainingKg").value(5.0))
                .andExpect(jsonPath("$.data.openedFeeds[0].remainingValue").doesNotExist());

        // Both undo orders are forbidden and cannot change persisted balances.
        for (int meal : List.of(1, 2)) {
            mvc.perform(delete(plan() + "/tasks").param("date", TODAY.toString()).param("taskKey", feedKey(meal)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.errorCode").value("DAILY_TASK_UNDO_FORBIDDEN"));
        }
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("98");
        mvc.perform(get(plan())).andExpect(jsonPath("$.data.openedFeeds[0].remainingKg").value(5.0))
                .andExpect(jsonPath("$.data.doneCount").value(2));
    }

    @Test
    void multipleAssignedSourcesRequireAChoiceAndCannotUseAnUnrelatedItem() throws Exception {
        long workerId = workerAccount("multiple.feed@farm.test");
        send(put("/api/barns/" + barnId + "/workers"), Map.of("workerIds", List.of(workerId))).andExpect(status().isOk());
        long otherStore = inventory.findById(feedItem).orElseThrow().getWarehouse().getId();
        long otherUnit = id(send(post("/api/measurement-units"), Map.of("code", "BAO50T", "name", "Bao 50kg test", "contentQuantity", 50, "contentUnit", "KG")));
        var original = inventory.findById(feedItem).orElseThrow();
        var alternative = new com.farmshift.backendFarmShift.entity.InventoryItem();
        alternative.setWarehouse(original.getWarehouse());
        alternative.setProduct(original.getProduct());
        alternative.setUnit(units.findById(otherUnit).orElseThrow());
        alternative.setPrice(new BigDecimal("320000"));
        alternative.setStock(BigDecimal.ZERO);
        long otherItem = inventory.saveAndFlush(alternative).getId();
        stock(otherItem, "20");
        send(put("/api/warehouse-categories/" + otherStore + "/workers"), Map.of("workerIds", List.of(workerId))).andExpect(status().isOk());
        mvc.perform(get(plan())).andExpect(jsonPath("$.data.tasks[0].stockSources.length()").value(2));
        confirm(feedKey(1), null, null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("STOCK_SOURCE_REQUIRED"));
        send(post(plan() + "/tasks"), Map.of("date", TODAY.toString(), "taskKey", feedKey(1), "sourceItemId", medicineItem))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("STOCK_SOURCE_INVALID"));
        send(post(plan() + "/tasks"), Map.of("date", TODAY.toString(), "taskKey", feedKey(1), "sourceItemId", otherItem)).andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("100");
        org.assertj.core.api.Assertions.assertThat(stockOf(otherItem)).isEqualByComparingTo("19");
    }

    @Test
    void neverUsesAnotherAreasStockOrTheWrongWarehouseKind() throws Exception {
        long otherArea = id(send(post("/api/farm-areas"), Map.of("name", "Khu khác")));
        long otherStore = warehouses.findAllByArea_Id(otherArea).stream().filter(w -> "FEED".equals(w.getKind())).findFirst().orElseThrow().getId();
        long otherItem = id(send(post("/api/inventory-items"), Map.of("warehouseId", otherStore, "name", "Higro 02 test", "unitId", bagUnit, "price", 1)));
        stock(otherItem, "100");
        long drugStore = inventory.findById(medicineItem).orElseThrow().getWarehouse().getId();
        long wrongKind = id(send(post("/api/inventory-items"), Map.of("warehouseId", drugStore, "name", "Higro 02 test", "unitId", bagUnit, "price", 2)));
        stock(wrongKind, "100");
        for (long invalid : List.of(otherItem, wrongKind)) {
            send(post(plan() + "/tasks"), Map.of("date", TODAY.toString(), "taskKey", feedKey(1), "sourceItemId", invalid))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("STOCK_SOURCE_INVALID"));
        }
        long areaId = inventory.findById(feedItem).orElseThrow().getWarehouse().getArea().getId();
        long secondBarn = id(send(post("/api/barns"), Map.of("areaId", areaId, "name", "Chuồng 2", "capacity", 50000, "areaM2", 1000)));
        long secondCycle = id(send(post("/api/barns/" + secondBarn + "/cycles"), Map.of("startDate", START.toString())));
        confirm(feedKey(1), null, null).andExpect(status().isOk());
        mvc.perform(get("/api/cycles/" + secondCycle)).andExpect(jsonPath("$.data.finance.feedCost").value(0));
        org.assertj.core.api.Assertions.assertThat(stockOf(feedItem)).isEqualByComparingTo("98");
        org.assertj.core.api.Assertions.assertThat(stockOf(otherItem)).isEqualByComparingTo("100");
        org.assertj.core.api.Assertions.assertThat(stockOf(wrongKind)).isEqualByComparingTo("100");
        mvc.perform(get("/api/cycles/" + cycleId)).andExpect(jsonPath("$.data.finance.feedCost").value(670000));
    }

    @Test
    void routineTasksAppearEvenOnZeroFlockCycleAndCanBeCheckedUncheckedAndConfiguredPerBarn() throws Exception {
        long areaId = inventory.findById(feedItem).orElseThrow().getWarehouse().getArea().getId();
        long emptyBarn = id(send(post("/api/barns"), Map.of("areaId", areaId, "name", "Chuồng Mới 0 Đàn", "capacity", 5000, "areaM2", 625)));
        long emptyCycle = id(send(post("/api/barns/" + emptyBarn + "/cycles"), Map.of("startDate", TODAY.toString())));

        // Even before importing any flock, all 3 default routine tasks appear in both cycle & farm daily plans.
        mvc.perform(get("/api/cycles/" + emptyCycle + "/daily-plan").param("date", TODAY.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.headcount").value(0))
                .andExpect(jsonPath("$.data.routineTasks.length()").value(3))
                .andExpect(jsonPath("$.data.routineTasks[0].code").value("CHANGE_LITTER"))
                .andExpect(jsonPath("$.data.routineTasks[0].title").value("Thay trấu"))
                .andExpect(jsonPath("$.data.routineTasks[0].done").doesNotExist());

        mvc.perform(get("/api/daily-plan").param("date", TODAY.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.cycleId == " + emptyCycle + ")].routineTasks.length()").value(3));

        // Routine task confirmation is permanent.
        send(post("/api/cycles/" + emptyCycle + "/routine-tasks"), Map.of("date", TODAY.toString(), "taskCode", "CHANGE_LITTER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.routineTasks[?(@.code == 'CHANGE_LITTER')].done.doneBy").isNotEmpty());

        mvc.perform(delete("/api/cycles/" + emptyCycle + "/routine-tasks")
                        .param("date", TODAY.toString())
                        .param("taskCode", "CHANGE_LITTER"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("ROUTINE_TASK_UNDO_FORBIDDEN"));
        mvc.perform(get("/api/cycles/" + emptyCycle + "/daily-plan"))
                .andExpect(jsonPath("$.data.routineTasks[0].done").exists());

        // Owner configures barn routine presets (disable WASH_BARN) -> reflected in work board & daily plan
        send(put("/api/barns/" + emptyBarn + "/routine-tasks"), Map.of("taskCodes", List.of("CHANGE_LITTER", "CLEAN_FEEDERS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mvc.perform(get("/api/cycles/" + emptyCycle + "/daily-plan").param("date", TODAY.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.routineTasks.length()").value(2));

        mvc.perform(get("/api/work-assignments").param("date", TODAY.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.barns[?(@.barnId == " + emptyBarn + ")].routineTaskCodes.length()").value(2));

        // Owner selects expanded presets + a custom self-defined tag, while duplicate preset title deduplicates cleanly
        send(put("/api/barns/" + emptyBarn + "/routine-tasks"), Map.of(
                "taskCodes", List.of("FEED_AND_WATER", "CHECK_EXHAUST_FANS", "CUSTOM:Thay trấu", "CUSTOM:Kiểm tra nguồn nước uống")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0]").value("CHANGE_LITTER"))
                .andExpect(jsonPath("$.data[1]").value("FEED_AND_WATER"))
                .andExpect(jsonPath("$.data[2]").value("CHECK_EXHAUST_FANS"))
                .andExpect(jsonPath("$.data[3]").value("CUSTOM:Kiểm tra nguồn nước uống"));

        // Invalid custom tag containing comma is rejected cleanly with 400
        send(put("/api/barns/" + emptyBarn + "/routine-tasks"), Map.of("taskCodes", List.of("CUSTOM:Việc, lỗi")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("ROUTINE_TASK_INVALID"));

        // Custom routine task confirmation is also permanent.
        send(post("/api/cycles/" + emptyCycle + "/routine-tasks"),
                Map.of("date", TODAY.toString(), "taskCode", "CUSTOM:Kiểm tra nguồn nước uống"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.routineTasks[3].title").value("Kiểm tra nguồn nước uống"))
                .andExpect(jsonPath("$.data.routineTasks[3].done.doneBy").isNotEmpty());

        mvc.perform(delete("/api/cycles/" + emptyCycle + "/routine-tasks")
                        .param("date", TODAY.toString())
                        .param("taskCode", "CUSTOM:Kiểm tra nguồn nước uống"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("ROUTINE_TASK_UNDO_FORBIDDEN"));
    }

}
