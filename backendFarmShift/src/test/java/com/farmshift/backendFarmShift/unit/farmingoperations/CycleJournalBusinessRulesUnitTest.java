package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.CycleExpenseRequest;
import com.farmshift.backendFarmShift.dto.request.WeightSampleRequest;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.BarnResponsibilityService;
import com.farmshift.backendFarmShift.service.BarnService;
import com.farmshift.backendFarmShift.service.FarmAreaService;
import com.farmshift.backendFarmShift.service.CycleRecordService;
import com.farmshift.backendFarmShift.service.CycleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CycleJournalBusinessRulesUnitTest {
    private final FarmingCycleRepository cycles = mock(FarmingCycleRepository.class);
    private final FeedRecordRepository feeds = mock(FeedRecordRepository.class);
    private final WeightSampleRepository weights = mock(WeightSampleRepository.class);
    private final CycleExpenseRepository expenses = mock(CycleExpenseRepository.class);
    private final BarnRepository barns = mock(BarnRepository.class);
    private final BarnService barnService = new BarnService(barns, mock(FarmAreaService.class), cycles,
            mock(BarnWorkerRepository.class), mock(WorkTaskRepository.class),
            mock(WorkTaskCheckRepository.class), mock(BarnResponsibilityService.class));
    private final CycleService cycleService = new CycleService(cycles, barnService,
            mock(FlockRepository.class), mock(FlockMovementRepository.class), feeds, weights, expenses,
            mock(CycleCarriedExpenseRepository.class), mock(PurchaseInvoiceRepository.class),
            mock(CycleOpenedFeedRepository.class), mock(WarehouseCategoryRepository.class), mock(InventoryItemRepository.class));
    private final CycleRecordService records = new CycleRecordService(cycleService, feeds, weights, expenses,
            mock(DailyTaskLogRepository.class));
    private final LocalDate entryDate = LocalDate.now(CycleService.VN_ZONE);
    private final LocalDate activeSince = entryDate.minusDays(11);
    private final FarmingCycle cycle = new FarmingCycle();

    @BeforeEach
    void activeCycle() {
        cycle.setId(1L);
        cycle.setStatus(CycleStatus.ACTIVE);
        cycle.setStartDate(activeSince);
        var barn = new Barn();
        barn.setId(2L);
        cycle.setBarn(barn);
        when(barns.findById(2L)).thenReturn(Optional.of(barn));
        when(cycles.findById(1L)).thenReturn(Optional.of(cycle));
    }

    @ParameterizedTest(name = "addWeightSample / {0} — records the weighing and its optional sample size")
    @CsvSource(value = {"UTCID01,NA", "UTCID02,10"}, nullValues = "NA")
    void storesWeighing(String id, Integer sampleSize) {
        when(weights.save(any(WeightSample.class))).thenAnswer(call -> {
            WeightSample saved = call.getArgument(0);
            saved.setId(2L);
            return saved;
        });
        var weight = new BigDecimal("1.25");

        var idSaved = records.addWeight(1L, new WeightSampleRequest(entryDate, weight, sampleSize, null), "owner");

        assertEquals(2L, idSaved);
        verify(weights).save(argThat(sample -> sample.getCycle() == cycle
                && sample.getSampleDate().equals(entryDate)
                && sample.getAvgWeightKg().equals(weight)
                && java.util.Objects.equals(sample.getSampleSize(), sampleSize)));
    }

    @Test
    @DisplayName("addWeightSample / UTCID06 — weighing date cannot precede cycle start")
    void rejectsEarlyWeighing() {
        var error = assertThrows(BadRequestException.class, () -> records.addWeight(1L,
                new WeightSampleRequest(activeSince.minusDays(1), new BigDecimal("1.25"), null, null), "owner"));
        assertEquals("CYCLE_DATE_OUT_OF_RANGE", error.getErrorCode());
        verifyNoInteractions(weights);
    }

    @ParameterizedTest(name = "addCycleExpense / {0} — stores category and expense amount")
    @CsvSource({"UTCID01,MEDICINE,50000", "UTCID02,OTHER,50000", "UTCID03,MEDICINE,1"})
    void storesExpense(String id, ExpenseCategory category, BigDecimal amount) {
        when(expenses.saveAndFlush(any(CycleExpense.class))).thenAnswer(call -> {
            CycleExpense saved = call.getArgument(0);
            saved.setId(3L);
            return saved;
        });

        var idSaved = records.addExpense(1L, new CycleExpenseRequest(entryDate, category, amount, null), "owner");

        assertEquals(3L, idSaved);
        verify(expenses).saveAndFlush(argThat(expense -> expense.getCycle() == cycle
                && expense.getExpenseDate().equals(entryDate)
                && expense.getCategory() == category
                && expense.getAmount().equals(amount)));
    }

    @Test
    @DisplayName("addCycleExpense / UTCID06 — expense date cannot precede cycle start")
    void rejectsEarlyExpense() {
        var error = assertThrows(BadRequestException.class, () -> records.addExpense(1L,
                new CycleExpenseRequest(activeSince.minusDays(1), ExpenseCategory.MEDICINE,
                        BigDecimal.valueOf(50000), null), "owner"));
        assertEquals("CYCLE_DATE_OUT_OF_RANGE", error.getErrorCode());
        verifyNoInteractions(expenses);
    }
}
