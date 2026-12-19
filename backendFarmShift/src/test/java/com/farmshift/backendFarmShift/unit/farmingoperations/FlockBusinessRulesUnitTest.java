package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.*;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FlockBusinessRulesUnitTest {
    private static final String ACTOR = "owner@example.test";
    private final LocalDate today = LocalDate.now(CycleService.VN_ZONE);
    private final FarmArea area = new FarmArea();
    private final Barn sourceBarn = barn(1L, "Nhà C2", 6000);
    private final Barn targetBarn = barn(2L, "Nhà B1", 6000);
    private final FarmingCycle sourceCycle = cycle();
    private final Flock flock = new Flock();
    private final FlockRepository flocks = mock(FlockRepository.class);
    private final FlockMovementRepository movements = mock(FlockMovementRepository.class);
    private final FarmingCycleRepository cycles = mock(FarmingCycleRepository.class);
    private final WeightSampleRepository weights = mock(WeightSampleRepository.class);
    private final BarnRepository barns = mock(BarnRepository.class);
    private final FarmingProgramRepository programs = mock(FarmingProgramRepository.class);
    private final SupplierRepository suppliers = mock(SupplierRepository.class);
    private final PurchaseService procurement = mock(PurchaseService.class);
    private final BarnService barnService = new BarnService(barns, mock(FarmAreaService.class), cycles,
            mock(BarnWorkerRepository.class), mock(WorkTaskRepository.class),
            mock(WorkTaskCheckRepository.class), mock(BarnResponsibilityService.class));
    private final CycleService cycleService = new CycleService(cycles, barnService, flocks, movements,
            mock(FeedRecordRepository.class), weights, mock(CycleExpenseRepository.class),
            mock(CycleCarriedExpenseRepository.class), mock(PurchaseInvoiceRepository.class),
            mock(CycleOpenedFeedRepository.class), mock(WarehouseCategoryRepository.class),
            mock(InventoryItemRepository.class));
    private final FlockService service = new FlockService(flocks, movements, cycles, weights,
            cycleService, barnService, new FarmingProgramService(programs, flocks, mock(InventoryItemRepository.class)),
            suppliers, procurement, mock(WebPushService.class), mock(FeedRecordRepository.class),
            mock(DailyTaskLogRepository.class), mock(CycleDiseaseRepository.class), mock(SalesOrderRepository.class));

    @BeforeEach
    void activeSourceFlock() {
        ReflectionTestUtils.setField(service, "entityManager", mock(EntityManager.class));
        area.setName("Khu Gà Mía");
        flock.setId(7L);
        flock.setCycle(sourceCycle);
        flock.setName("GÀ TA LẠC THỦY C2");
        flock.setGender(FlockGender.MIXED);
        flock.setSourceType(FlockSource.PURCHASE);
        flock.setStatus(FlockStatus.ACTIVE);
        flock.setImportDate(today.minusDays(6));
        flock.setAgeAtImport(3);
        flock.setImportAvgWeight(new BigDecimal("0.4"));
        flock.setUnitPrice(new BigDecimal("2000"));
        setQuantity(2773);
        when(cycles.findById(10L)).thenReturn(Optional.of(sourceCycle));
        when(flocks.findById(7L)).thenReturn(Optional.of(flock));
        when(barns.findById(1L)).thenReturn(Optional.of(sourceBarn));
        when(barns.findById(2L)).thenReturn(Optional.of(targetBarn));
        when(movements.save(any(FlockMovement.class))).thenAnswer(call -> call.getArgument(0));
        when(flocks.save(any(Flock.class))).thenAnswer(call -> {
            Flock saved = call.getArgument(0);
            saved.setId(8L);
            return saved;
        });
        when(cycles.saveAndFlush(any(FarmingCycle.class))).thenAnswer(call -> {
            FarmingCycle saved = call.getArgument(0);
            saved.setId(11L);
            return saved;
        });
    }

    @ParameterizedTest(name = "transferFlock / {0} — transfers {1} birds and records both movements")
    @CsvSource({"UTCID01,1,-6", "UTCID02,1386,0", "UTCID03,2773,0"})
    void transfersFlock(String id, int quantity, int dateOffset) {
        var date = today.plusDays(dateOffset);
        var weight = quantity == 1386 ? new BigDecimal("1.25") : null;

        var result = service.transfer(7L, new FlockTransferRequest(
                2L, quantity, date, quantity == 1386 ? null : flock.getName(), weight, null), ACTOR);

        assertAll(
                () -> assertEquals(quantity, result.quantity()),
                () -> assertEquals(2773 - quantity, flock.getQuantity()),
                () -> assertEquals(2773 - quantity, sourceBarn.getCurrentQuantity()),
                () -> assertEquals(quantity, targetBarn.getCurrentQuantity()),
                () -> assertEquals(quantity == 2773 ? FlockStatus.ARCHIVED : FlockStatus.ACTIVE, flock.getStatus()),
                () -> assertEquals(FlockSource.TRANSFER, result.sourceType()));
        var captured = org.mockito.ArgumentCaptor.forClass(FlockMovement.class);
        verify(movements, times(2)).save(captured.capture());
        assertEquals(List.of(FlockMovementType.TRANSFER_OUT, FlockMovementType.TRANSFER_IN),
                captured.getAllValues().stream().map(FlockMovement::getType).toList());
    }

    @ParameterizedTest(name = "transferFlock / {0} — rejects invalid transfer without recording a movement")
    @CsvSource({
        "UTCID07,2,2774,0,2773,6000,FLOCK_INSUFFICIENT",
        "UTCID08,2,1,-7,2773,6000,FLOCK_DATE_BEFORE_IMPORT",
        "UTCID09,2,1,1,2773,6000,CYCLE_DATE_OUT_OF_RANGE",
        "UTCID15,1,1,0,2773,6000,TRANSFER_SAME_BARN",
        "UTCID16,2,1386,0,1000,6000,FLOCK_INSUFFICIENT",
        "UTCID17,2,1386,0,2773,1000,FLOCK_OVER_CAPACITY",
        "UTCID18,2,1,-6,2773,6000,TRANSFER_BEFORE_LAST_CYCLE"
    })
    void rejectsInvalidTransfer(String id, long to, int quantity, int dateOffset, int available, int capacity, String code) {
        setQuantity(available);
        targetBarn.setCapacity(capacity);
        if ("UTCID18".equals(id)) {
            when(cycles.lastEndDate(2L)).thenReturn(today.minusDays(5));
        }

        var error = assertThrows(BadRequestException.class, () -> service.transfer(7L,
                new FlockTransferRequest(to, quantity, today.plusDays(dateOffset), "Đàn chuyển", null, null), ACTOR));

        assertEquals(code, error.getErrorCode());
        assertEquals(available, flock.getQuantity());
        assertEquals(0, targetBarn.getCurrentQuantity());
        verifyNoInteractions(movements);
    }

    @ParameterizedTest(name = "recordFlockLoss / {0} — records {1} and reduces flock and barn counts")
    @CsvSource({"UTCID01,DEATH", "UTCID02,CULL"})
    void recordsLoss(String id, FlockMovementType type) {
        setQuantity(100);

        var result = service.recordLoss(7L, new FlockLossRequest(type, today, 1, null, null, null), ACTOR);

        assertEquals(type, result.type());
        assertEquals(1, result.quantity());
        assertEquals(99, flock.getQuantity());
        assertEquals(99, sourceBarn.getCurrentQuantity());
    }

    @ParameterizedTest(name = "recordFlockLoss / {0} — rejects invalid quantity or date")
    @CsvSource({"UTCID06,101,0,FLOCK_INSUFFICIENT", "UTCID07,1,-7,FLOCK_DATE_BEFORE_IMPORT"})
    void rejectsInvalidLoss(String id, int quantity, int dateOffset, String code) {
        setQuantity(100);

        var error = assertThrows(BadRequestException.class, () -> service.recordLoss(7L,
                new FlockLossRequest(FlockMovementType.DEATH, today.plusDays(dateOffset), quantity, null, null, null), ACTOR));

        assertEquals(code, error.getErrorCode());
        assertEquals(100, flock.getQuantity());
        verifyNoInteractions(movements);
    }

    @ParameterizedTest(name = "createDailyLog / {0} — saves mortality cause and optional photo")
    @CsvSource({"UTCID01,0,Bệnh,true", "UTCID02,-1,Đè/ngạt,false"})
    void recordsMortalityJournal(String id, int offset, String reason, boolean withPhoto) {
        var photos = withPhoto ? List.of("/img/test-loss.png") : List.<String>of();
        var note = withPhoto ? reason + ". Cần điều chỉnh" : reason;

        var result = service.recordLoss(7L, new FlockLossRequest(
                FlockMovementType.DEATH, today.plusDays(offset), 20, null, note, photos), ACTOR);

        assertEquals(note, result.note());
        assertEquals(photos, result.photoUrls());
        assertEquals(2753, flock.getQuantity());
    }

    @Test
    @DisplayName("createDailyLog / UTCID03 — rejects mortality dated tomorrow")
    void rejectsFutureDailyLog() {
        var error = assertThrows(BadRequestException.class, () -> service.recordLoss(7L,
                new FlockLossRequest(FlockMovementType.DEATH, today.plusDays(1), 20, null, "Nóng", null), ACTOR));
        assertEquals("CYCLE_DATE_OUT_OF_RANGE", error.getErrorCode());
        verifyNoInteractions(movements);
    }

    @ParameterizedTest(name = "harvestFlock / {0} — calculates proceeds and archives the emptied flock")
    @CsvSource({"UTCID01,60000,12000000", "UTCID02,0,0"})
    void harvestsAllBirds(String id, long price, long expectedAmount) {
        setQuantity(100);

        var result = service.harvest(7L, new FlockHarvestRequest(today, 100, BigDecimal.valueOf(200),
                BigDecimal.valueOf(price), null), ACTOR);

        assertEquals(FlockMovementType.HARVEST, result.type());
        assertEquals(0, result.amount().compareTo(BigDecimal.valueOf(expectedAmount)));
        assertEquals(0, sourceBarn.getCurrentQuantity());
        assertEquals(FlockStatus.ARCHIVED, flock.getStatus());
    }

    @ParameterizedTest(name = "harvestFlock / {0} — refuses invalid quantity or date")
    @CsvSource({"UTCID03,101,0,FLOCK_INSUFFICIENT", "UTCID07,100,-7,FLOCK_DATE_BEFORE_IMPORT"})
    void rejectsInvalidHarvest(String id, int quantity, int dateOffset, String code) {
        setQuantity(100);

        var error = assertThrows(BadRequestException.class, () -> service.harvest(7L,
                new FlockHarvestRequest(today.plusDays(dateOffset), quantity, BigDecimal.valueOf(200),
                        BigDecimal.valueOf(60000), null), ACTOR));

        assertEquals(code, error.getErrorCode());
        assertEquals(100, flock.getQuantity());
        verifyNoInteractions(movements);
    }

    @ParameterizedTest(name = "importFlock / {0} — records receipt and forwards payment status to purchasing")
    @CsvSource({"UTCID01,Trả sau", "UTCID15,Thanh toán hoàn tất"})
    void importsFlockWithSupplier(String id, String paymentStatus) {
        sourceBarn.setCurrentQuantity(0);
        sourceBarn.setCapacity(4000);
        var supplier = new Supplier();
        supplier.setId(4L);
        supplier.setName("Tập đoàn Dabaco Việt Nam");
        when(suppliers.findById(4L)).thenReturn(Optional.of(supplier));
        program(75);
        var invoice = new PurchaseInvoice();
        invoice.setId(23L);
        invoice.setCode("PN000023");
        when(procurement.createForFlock(any(Flock.class), eq(supplier), eq(paymentStatus))).thenReturn(invoice);

        var result = service.importFlock(10L, importRequest(today, 4000, paymentStatus), ACTOR);

        assertEquals(4000, sourceBarn.getCurrentQuantity());
        assertEquals(4000, result.quantity());
        assertEquals(23L, result.purchaseInvoiceId());
        verify(procurement).createForFlock(any(Flock.class), eq(supplier), eq(paymentStatus));
    }

    @Test
    @DisplayName("importFlock / UTCID12 — backend records flock intake without a supplier invoice")
    void importsFlockWithoutSupplier() {
        sourceBarn.setCurrentQuantity(0);
        sourceBarn.setCapacity(4000);
        program(75);
        var request = new FlockImportRequest("MÍA-DABACO TRỐNG", 3L, FlockGender.MALE, today, 3, 4000,
                new BigDecimal("0.4"), BigDecimal.valueOf(2000), null, null, null, "Trả sau");

        var result = service.importFlock(10L, request, ACTOR);

        assertEquals(4000, result.quantity());
        assertEquals(4000, sourceBarn.getCurrentQuantity());
        assertNull(result.purchaseInvoiceId());
        verifyNoInteractions(procurement, suppliers);
    }

    @ParameterizedTest(name = "importFlock / {0} — prevents receipt outside date or capacity limits")
    @CsvSource({"UTCID04,1,4000,CYCLE_DATE_OUT_OF_RANGE", "UTCID05,-1,4000,CYCLE_DATE_OUT_OF_RANGE",
            "UTCID10,0,4001,FLOCK_OVER_CAPACITY"})
    void rejectsInvalidImport(String id, int dateOffset, int quantity, String code) {
        sourceCycle.setStartDate(today);
        sourceBarn.setCapacity(4000);
        sourceBarn.setCurrentQuantity(0);

        var error = assertThrows(BadRequestException.class,
                () -> service.importFlock(10L, importRequest(today.plusDays(dateOffset), quantity, "Trả sau"), ACTOR));

        assertEquals(code, error.getErrorCode());
        assertEquals(0, sourceBarn.getCurrentQuantity());
        verifyNoInteractions(movements, procurement);
    }

    @Test
    @DisplayName("importFlock / UTCID06 — rejects a second receipt more than 3 days after the first")
    void preventsImportsOutsideTheThreeDayWindow() {
        flock.setImportDate(today.minusDays(4));
        when(flocks.findAllByCycleIdOrderByImportDateAscIdAsc(10L)).thenReturn(List.of(flock));

        var error = assertThrows(BadRequestException.class,
                () -> service.importFlock(10L, importRequest(today, 4000, "Trả sau"), ACTOR));

        assertEquals("FLOCK_IMPORT_WINDOW", error.getErrorCode());
        verifyNoInteractions(movements, procurement);
    }

    @Nested
    @DisplayName("assignProgramToFlock")
    class AssignProgramToFlock {
        @ParameterizedTest(name = "assignProgramToFlock / {0} — checks flock age against program duration")
        @CsvSource({"UTCID01,87,90,true,true", "UTCID02,17,90,false,true",
                "UTCID03,50,90,false,true", "UTCID04,87,80,true,false"})
        void checksProgramDuration(String id, int age, int duration, boolean applyToBatch, boolean accepted) {
            assertProgramAssignment(age, duration, applyToBatch, accepted);
        }
    }

    @Nested
    @DisplayName("assignProgramToBatch")
    class AssignProgramToBatch {
        @ParameterizedTest(name = "assignProgramToBatch / {0} — checks flock age against program duration")
        @CsvSource({"UTCID01,10,15,true", "UTCID02,42,15,false", "UTCID03,42,90,true"})
        void checksProgramDuration(String id, int age, int duration, boolean accepted) {
            assertProgramAssignment(age, duration, true, accepted);
        }
    }

    private void assertProgramAssignment(int age, int duration, boolean all, boolean accepted) {
        flock.setAgeAtImport(age - 6);
        var program = program(duration);
        if (all) {
            when(flocks.findAllByCycleIdForUpdate(10L)).thenReturn(List.of(flock));
        }
        var request = new FlockProgramRequest(3L);

        Runnable assign = all ? () -> service.assignProgramToCycle(10L, request)
                : () -> service.assignProgram(7L, request);
        if (accepted) {
            assign.run();
            assertSame(program, flock.getProgram());
        } else {
            var error = assertThrows(BadRequestException.class, assign::run);
            assertEquals("FLOCK_PROGRAM_TOO_SHORT", error.getErrorCode());
            assertNull(flock.getProgram());
        }
    }

    private FlockImportRequest importRequest(LocalDate date, int quantity, String paymentStatus) {
        return new FlockImportRequest("MÍA-DABACO TRỐNG", 3L, FlockGender.MALE, date, 3, quantity,
                new BigDecimal("0.4"), BigDecimal.valueOf(2000), null, null, 4L, paymentStatus);
    }

    private FarmingProgram program(int duration) {
        var program = new FarmingProgram();
        program.setId(3L);
        program.setName("Chương trình nuôi");
        program.setDurationDays(duration);
        when(programs.findById(3L)).thenReturn(Optional.of(program));
        return program;
    }

    private void setQuantity(int quantity) {
        sourceBarn.setCurrentQuantity(quantity);
        flock.setImportQuantity(quantity);
        flock.setQuantity(quantity);
    }

    private Barn barn(long id, String name, int capacity) {
        var barn = new Barn();
        barn.setId(id);
        barn.setArea(area);
        barn.setName(name);
        barn.setCapacity(capacity);
        return barn;
    }

    private FarmingCycle cycle() {
        var cycle = new FarmingCycle();
        cycle.setId(10L);
        cycle.setStatus(CycleStatus.ACTIVE);
        cycle.setBarn(sourceBarn);
        cycle.setStartDate(today.minusDays(10));
        return cycle;
    }
}
