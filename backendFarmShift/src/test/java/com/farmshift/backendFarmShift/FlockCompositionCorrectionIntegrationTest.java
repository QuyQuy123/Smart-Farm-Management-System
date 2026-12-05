package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@WithMockUser(username = "owner@farm.test", authorities = "ROLE_FARM_OWNER")
class FlockCompositionCorrectionIntegrationTest {
    private static final LocalDate TODAY = LocalDate.now(com.farmshift.backendFarmShift.service.CycleService.VN_ZONE);
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired EntityManager em;
    @Autowired FlockRepository flocks;
    @Autowired BarnRepository barns;
    @Autowired FarmingCycleRepository cycles;
    @Autowired PurchaseInvoiceRepository invoices;
    @Autowired FlockMovementRepository movements;
    long barnId, cycleId, programId, supplierId, otherSupplierId;

    @BeforeEach
    void setup() throws Exception {
        long areaId = created(send(post("/api/farm-areas"), Map.of("name", "Khu ràng buộc đàn")));
        barnId = created(send(post("/api/barns"), Map.of("areaId", areaId, "name", "Chuồng kiểm tra đàn", "capacity", 1000, "areaM2", 200)));
        cycleId = created(send(post("/api/barns/" + barnId + "/cycles"), Map.of("startDate", TODAY.minusDays(10).toString())));
        programId = created(send(post("/api/farming-programs"), Map.of("name", "Chương trình kiểm tra đàn", "breed", "Gà Mía", "durationDays", 90,
                "steps", List.of(Map.of("category", "FEED", "name", "Cám con", "dayFrom", 1, "dayTo", 90, "quantity", 50, "mealsPerDay", 3)))));
        long type = created(send(post("/api/product-types"), Map.of("name", "Con giống kiểm tra đàn")));
        supplierId = supplier("Giống A", "0912345678", type);
        otherSupplierId = supplier("Giống B", "0912345679", type);
    }

    private long supplier(String name, String phone, long type) throws Exception {
        return created(send(post("/api/suppliers"), Map.of("name", name, "representative", "Người bán", "phone", phone, "productTypeId", type)));
    }
    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)));
    }
    private JsonNode data(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsString()).path("data");
    }
    private long created(ResultActions result) throws Exception {
        return data(result.andExpect(status().isCreated())).path("id").asLong();
    }
    private Map<String, Object> request(FlockGender gender, int quantity, Long supplier) {
        Map<String, Object> body = new HashMap<>(Map.of("name", "Đàn " + gender, "gender", gender.name(), "importDate", TODAY.toString(),
                "ageAtImport", 1, "quantity", quantity, "avgWeight", new BigDecimal("0.040"), "unitPrice", 12000, "paymentStatus", "Trả sau"));
        if (supplier != null) body.put("supplierId", supplier);
        return body;
    }
    private JsonNode importFlock(FlockGender gender, int quantity, Long supplier) throws Exception {
        return data(send(post("/api/cycles/" + cycleId + "/flocks"), request(gender, quantity, supplier)).andExpect(status().isCreated()));
    }
    private void assertBirds(int quantity) {
        em.flush(); em.clear();
        assertEquals(quantity, barns.findById(barnId).orElseThrow().getCurrentQuantity());
    }
    private void assertCorrectionBlocked(long id, Map<String, Object> values, String code) throws Exception {
        send(put("/api/flocks/" + id), values).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value(code));
        mvc.perform(delete("/api/flocks/" + id)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value(code));
    }

    @ParameterizedTest @EnumSource(FlockGender.class)
    void firstFlockMayBeAnyGender(FlockGender gender) throws Exception {
        JsonNode flock = importFlock(gender, 100, null);
        assertEquals(gender.name(), flock.path("gender").asText());
        assertBirds(100);
    }

    @ParameterizedTest
    @CsvSource({"MALE,MALE,FLOCK_GENDER_DUPLICATE", "FEMALE,FEMALE,FLOCK_GENDER_DUPLICATE",
            "MIXED,MIXED,FLOCK_GENDER_MIXED", "MIXED,MALE,FLOCK_GENDER_MIXED", "MIXED,FEMALE,FLOCK_GENDER_MIXED",
            "MALE,MIXED,FLOCK_GENDER_MIXED", "FEMALE,MIXED,FLOCK_GENDER_MIXED"})
    void invalidSecondGenderCannotChangeBirdsOrCreateAnInvoice(FlockGender first, FlockGender second, String code) throws Exception {
        importFlock(first, 100, supplierId);
        long invoiceCount = invoices.count();
        long movementCount = movements.count();
        var result = send(post("/api/cycles/" + cycleId + "/flocks"), request(second, 200, supplierId))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value(code));
        String message = mapper.readTree(result.andReturn().getResponse().getContentAsString()).path("message").asText();
        assertTrue(message.contains("đàn") || message.contains("lứa"), message);
        assertEquals(invoiceCount, invoices.count()); assertEquals(movementCount, movements.count());
        assertEquals(1, flocks.findAllByCycleIdOrderByImportDateAscIdAsc(cycleId).size());
        assertBirds(100);
    }

    @ParameterizedTest @CsvSource({"MALE,FEMALE", "FEMALE,MALE"})
    void complementaryPairIsAllowedAndThenLocksEveryGender(FlockGender first, FlockGender second) throws Exception {
        importFlock(first, 100, null); importFlock(second, 200, null);
        for (FlockGender gender : FlockGender.values()) {
            send(post("/api/cycles/" + cycleId + "/flocks"), request(gender, 10, null))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("FLOCK_GENDER_FULL"));
        }
        assertBirds(300);
    }

    @ParameterizedTest @CsvSource({"ARCHIVED,PURCHASE", "ACTIVE,TRANSFER"})
    void archivedOrTransferredFlocksStillReserveTheirGender(FlockStatus status, FlockSource source) throws Exception {
        long id = importFlock(FlockGender.MALE, 100, null).path("id").asLong();
        var flock = flocks.findById(id).orElseThrow(); flock.setStatus(status); flock.setSourceType(source);
        if (status == FlockStatus.ARCHIVED) {
            flock.setQuantity(0); barns.findById(barnId).orElseThrow().setCurrentQuantity(0);
        }
        em.flush(); em.clear();
        send(post("/api/cycles/" + cycleId + "/flocks"), request(FlockGender.MALE, 10, null))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("FLOCK_GENDER_DUPLICATE"));
        send(post("/api/cycles/" + cycleId + "/flocks"), request(FlockGender.MIXED, 10, null))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("FLOCK_GENDER_MIXED"));
    }

    @ParameterizedTest @CsvSource({"true", "false"})
    void legacyInvalidCompositionCanBeCorrectedByEditingOrDeleting(boolean deleteMistake) throws Exception {
        long firstId = importFlock(FlockGender.MALE, 100, null).path("id").asLong();
        var first = flocks.findById(firstId).orElseThrow();
        var duplicate = new Flock(); duplicate.setCycle(first.getCycle()); duplicate.setName("Đàn trống nhập nhầm cũ");
        duplicate.setGender(FlockGender.MALE); duplicate.setSourceType(FlockSource.PURCHASE); duplicate.setImportDate(TODAY);
        duplicate.setAgeAtImport(1); duplicate.setImportQuantity(20); duplicate.setQuantity(20);
        duplicate.setImportAvgWeight(new BigDecimal("0.040")); duplicate.setUnitPrice(BigDecimal.ZERO); duplicate.setStatus(FlockStatus.ACTIVE);
        em.persist(duplicate);
        var initial = new FlockMovement(); initial.setFlock(duplicate); initial.setType(FlockMovementType.IMPORT);
        initial.setMovementDate(TODAY); initial.setQuantity(20); initial.setWeightKg(new BigDecimal("0.800")); initial.setCreatedBy("owner@farm.test"); em.persist(initial);
        barns.findById(barnId).orElseThrow().setCurrentQuantity(120); em.flush();
        send(post("/api/cycles/" + cycleId + "/flocks"), request(FlockGender.FEMALE, 10, null))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("FLOCK_COMPOSITION_INVALID"));
        if (deleteMistake) {
            mvc.perform(delete("/api/flocks/" + duplicate.getId())).andExpect(status().isOk());
            importFlock(FlockGender.FEMALE, 20, null);
        } else {
            send(put("/api/flocks/" + duplicate.getId()), request(FlockGender.FEMALE, 20, null)).andExpect(status().isOk());
        }
        assertBirds(120);
        assertEquals(2, flocks.findAllByCycleIdOrderByImportDateAscIdAsc(cycleId).size());
    }

    @Test
    void correctionCapacityFailureKeepsInvoiceAndBirdCounts() throws Exception {
        JsonNode original = importFlock(FlockGender.MALE, 100, supplierId);
        importFlock(FlockGender.FEMALE, 200, null);
        long id = original.path("id").asLong(), invoiceId = original.path("purchaseInvoiceId").asLong();
        send(put("/api/flocks/" + id), request(FlockGender.MALE, 900, supplierId))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("FLOCK_OVER_CAPACITY"));
        assertBirds(300); assertEquals(100, flocks.findById(id).orElseThrow().getQuantity());
        assertEquals(1200000L, invoices.findById(invoiceId).orElseThrow().getTotalAmount());
    }

    @Test
    void pristineCorrectionUpdatesImportMovementInvoiceAndSupplierDebtThenDeletesAtomically() throws Exception {
        JsonNode original = importFlock(FlockGender.MALE, 100, supplierId);
        long id = original.path("id").asLong(), invoiceId = original.path("purchaseInvoiceId").asLong();
        String code = original.path("purchaseInvoiceCode").asText();
        var changed = request(FlockGender.FEMALE, 120, otherSupplierId);
        changed.put("name", "Đàn sửa đúng"); changed.put("unitPrice", 7000); changed.put("avgWeight", new BigDecimal("0.050"));
        send(put("/api/flocks/" + id), changed).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.gender").value("FEMALE"))
                .andExpect(jsonPath("$.data.quantity").value(120))
                .andExpect(jsonPath("$.data.purchaseInvoiceId").value(invoiceId))
                .andExpect(jsonPath("$.data.purchaseInvoiceCode").value(code));
        assertBirds(120);
        var invoice = invoices.findById(invoiceId).orElseThrow();
        assertEquals(840000L, invoice.getTotalAmount()); assertEquals(otherSupplierId, invoice.getSupplier().getId());
        assertEquals(0L, invoices.calculateCurrentDebtBySupplier(supplierId));
        assertEquals(840000L, invoices.calculateCurrentDebtBySupplier(otherSupplierId));
        var imports = movements.findAllByFlock_Cycle_IdOrderByMovementDateAscIdAsc(cycleId);
        assertEquals(1, imports.size()); assertEquals(FlockMovementType.IMPORT, imports.getFirst().getType());
        assertEquals(120, imports.getFirst().getQuantity());
        assertEquals(0, new BigDecimal("6.000").compareTo(imports.getFirst().getWeightKg()));
        changed.put("quantity", 80);
        send(put("/api/flocks/" + id), changed).andExpect(status().isOk()).andExpect(jsonPath("$.data.quantity").value(80));
        assertBirds(80);
        assertEquals(560000L, invoices.findById(invoiceId).orElseThrow().getTotalAmount());
        assertEquals(80, movements.findAllByFlock_Cycle_IdOrderByMovementDateAscIdAsc(cycleId).getFirst().getQuantity());
        mvc.perform(delete("/api/flocks/" + id)).andExpect(status().isOk());
        assertBirds(0);
        assertFalse(flocks.existsById(id)); assertFalse(invoices.existsById(invoiceId));
        assertTrue(movements.findAllByFlock_Cycle_IdOrderByMovementDateAscIdAsc(cycleId).isEmpty());
        assertEquals(0L, invoices.calculateCurrentDebtBySupplier(otherSupplierId));
        importFlock(FlockGender.MIXED, 10, null);
        assertBirds(10);
    }

    @Test
    void editingExcludesItselfButCannotDuplicateTheOtherFlock() throws Exception {
        JsonNode male = importFlock(FlockGender.MALE, 100, supplierId);
        importFlock(FlockGender.FEMALE, 200, null);
        long id = male.path("id").asLong(), invoiceId = male.path("purchaseInvoiceId").asLong();
        send(put("/api/flocks/" + id), request(FlockGender.MALE, 120, supplierId)).andExpect(status().isOk());
        send(put("/api/flocks/" + id), request(FlockGender.FEMALE, 300, supplierId))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("FLOCK_GENDER_DUPLICATE"));
        assertBirds(320);
        assertEquals(120, flocks.findById(id).orElseThrow().getImportQuantity());
        assertEquals(1440000L, invoices.findById(invoiceId).orElseThrow().getTotalAmount());
    }

    @Test
    void programOnAnySiblingLocksAllCorrectionsAndCannotBeInjectedThroughEdit() throws Exception {
        long male = importFlock(FlockGender.MALE, 100, null).path("id").asLong();
        long female = importFlock(FlockGender.FEMALE, 100, null).path("id").asLong();
        var assignViaEdit = request(FlockGender.MALE, 100, null); assignViaEdit.put("programId", programId);
        send(put("/api/flocks/" + male), assignViaEdit).andExpect(status().isBadRequest());
        assertNull(flocks.findById(male).orElseThrow().getProgram());
        send(put("/api/flocks/" + male + "/program"), Map.of("programId", programId)).andExpect(status().isOk());
        assertCorrectionBlocked(female, request(FlockGender.FEMALE, 200, null), "FLOCK_CORRECTION_LOCKED");
        assertCorrectionBlocked(male, request(FlockGender.MALE, 200, null), "FLOCK_CORRECTION_LOCKED");
        assertBirds(200);
    }

    @ParameterizedTest @CsvSource({"ROLE_FARM_WORKER", "ROLE_ACCOUNTANT"})
    void correctionsRemainOwnerOnly(String authority) throws Exception {
        long id = importFlock(FlockGender.MALE, 100, null).path("id").asLong();
        send(put("/api/flocks/" + id).with(user("other@farm.test").authorities(() -> authority)), request(FlockGender.MALE, 200, null))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/flocks/" + id).with(user("other@farm.test").authorities(() -> authority))).andExpect(status().isForbidden());
        assertBirds(100);
    }

    @ParameterizedTest @CsvSource({"true", "false"})
    void paidInvoicesBlockBothCorrectionAndDeletion(boolean paidAtImport) throws Exception {
        var body = request(FlockGender.MALE, 100, supplierId);
        if (paidAtImport) body.put("paymentStatus", "Thanh toán hoàn tất");
        var original = data(send(post("/api/cycles/" + cycleId + "/flocks"), body).andExpect(status().isCreated()));
        long id = original.path("id").asLong(), invoiceId = original.path("purchaseInvoiceId").asLong();
        if (!paidAtImport) send(post("/api/purchases/" + invoiceId + "/pay"), Map.of("amount", 1000)).andExpect(status().isOk());
        long paid = invoices.findById(invoiceId).orElseThrow().getPaidAmount();
        assertCorrectionBlocked(id, request(FlockGender.MALE, 200, supplierId), "FLOCK_INVOICE_FINALIZED");
        assertBirds(100); assertEquals(paid, invoices.findById(invoiceId).orElseThrow().getPaidAmount());
    }

    @Test
    void flockMovementProtectsHistoryBeforeAProgramIsAssigned() throws Exception {
        long id = importFlock(FlockGender.MALE, 100, null).path("id").asLong();
        send(post("/api/flocks/" + id + "/losses"), Map.of("type", "DEATH", "movementDate", TODAY.toString(), "quantity", 1))
                .andExpect(status().isCreated());
        assertCorrectionBlocked(id, request(FlockGender.MALE, 200, null), "FLOCK_CORRECTION_LOCKED");
        assertBirds(99);
    }

    @ParameterizedTest @CsvSource({"FEED", "WEIGHT"})
    void cycleJournalAlonePreventsCorrectionWithoutAnyProgramOrFlockMovement(String kind) throws Exception {
        long id = importFlock(FlockGender.MALE, 100, null).path("id").asLong();
        if ("FEED".equals(kind)) {
            send(post("/api/cycles/" + cycleId + "/feed-records"), Map.of("recordDate", TODAY.toString(), "feedName", "Cám ngoài chương trình", "quantityKg", 1, "unitPrice", 1000))
                    .andExpect(status().isCreated());
        } else {
            send(post("/api/cycles/" + cycleId + "/weight-samples"), Map.of("sampleDate", TODAY.toString(), "avgWeightKg", new BigDecimal("0.050"), "sampleSize", 10))
                    .andExpect(status().isCreated());
        }
        assertCorrectionBlocked(id, request(FlockGender.MALE, 200, null), "FLOCK_CORRECTION_LOCKED");
        assertBirds(100);
    }

    @Test
    void correctionCreatesOrRemovesOnlyUnpaidInvoicesAsSupplierAndPriceChange() throws Exception {
        long id = importFlock(FlockGender.MALE, 100, null).path("id").asLong();
        var values = request(FlockGender.MALE, 100, supplierId);
        JsonNode added = data(send(put("/api/flocks/" + id), values).andExpect(status().isOk()));
        long invoiceId = added.path("purchaseInvoiceId").asLong();
        assertTrue(invoiceId > 0); assertEquals(1200000L, invoices.calculateCurrentDebtBySupplier(supplierId));
        values.put("unitPrice", 0);
        send(put("/api/flocks/" + id), values).andExpect(status().isOk()).andExpect(jsonPath("$.data.purchaseInvoiceId").isEmpty());
        assertFalse(invoices.existsById(invoiceId)); assertEquals(0L, invoices.calculateCurrentDebtBySupplier(supplierId));
        values.put("unitPrice", 12000);
        JsonNode again = data(send(put("/api/flocks/" + id), values).andExpect(status().isOk()));
        long secondId = again.path("purchaseInvoiceId").asLong(); assertTrue(secondId > 0);
        values.remove("supplierId");
        send(put("/api/flocks/" + id), values).andExpect(status().isOk()).andExpect(jsonPath("$.data.purchaseInvoiceId").isEmpty());
        assertFalse(invoices.existsById(secondId)); assertEquals(0L, invoices.calculateCurrentDebtBySupplier(supplierId));
        assertBirds(100);
    }

    @Test
    void transferredFlocksAndClosedCyclesCannotBeCorrected() throws Exception {
        long id = importFlock(FlockGender.MALE, 100, null).path("id").asLong();
        var flock = flocks.findById(id).orElseThrow(); flock.setSourceType(FlockSource.TRANSFER); em.flush();
        assertCorrectionBlocked(id, request(FlockGender.MALE, 200, null), "FLOCK_CORRECTION_LOCKED");
        flock = flocks.findById(id).orElseThrow(); flock.setSourceType(FlockSource.PURCHASE);
        var cycle = cycles.findById(cycleId).orElseThrow(); cycle.setStatus(CycleStatus.CLOSED); cycle.setEndDate(TODAY); em.flush();
        send(put("/api/flocks/" + id), request(FlockGender.MALE, 200, null)).andExpect(status().is4xxClientError());
        mvc.perform(delete("/api/flocks/" + id)).andExpect(status().is4xxClientError());
        assertBirds(100);
    }

    @Test
    void correctingHistoricalEntryDoesNotReopenTheThreeDayImportWindow() throws Exception {
        var body = request(FlockGender.MALE, 100, null);
        body.put("importDate", TODAY.minusDays(5).toString());
        long id = data(send(post("/api/cycles/" + cycleId + "/flocks"), body).andExpect(status().isCreated())).path("id").asLong();
        var correction = new HashMap<>(body); correction.put("name", "Sửa nhầm tên sau hạn");
        send(put("/api/flocks/" + id), correction).andExpect(status().isOk());
        var second = request(FlockGender.FEMALE, 100, null); second.put("importDate", TODAY.minusDays(5).toString());
        send(post("/api/cycles/" + cycleId + "/flocks"), second).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("FLOCK_IMPORT_CLOSED"));
    }
}
