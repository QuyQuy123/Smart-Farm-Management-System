package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.CloseCycleRequest;
import com.farmshift.backendFarmShift.dto.request.StartCycleRequest;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.BarnService;
import com.farmshift.backendFarmShift.service.CycleService;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CycleLifecycleUnitTest {
    private final FarmingCycleRepository cycles = mock(FarmingCycleRepository.class);
    private final FlockRepository flocks = mock(FlockRepository.class);
    private final FlockMovementRepository movements = mock(FlockMovementRepository.class);
    private final BarnRepository barns = mock(BarnRepository.class);
    private final CycleService service = new CycleService(cycles, mock(BarnService.class), flocks, movements,
            mock(FeedRecordRepository.class), mock(WeightSampleRepository.class), mock(CycleExpenseRepository.class),
            mock(CycleCarriedExpenseRepository.class), mock(PurchaseInvoiceRepository.class),
            mock(CycleOpenedFeedRepository.class), mock(WarehouseCategoryRepository.class),
            mock(InventoryItemRepository.class));

    private final LocalDate today = LocalDate.now(CycleService.VN_ZONE);
    private final Barn barn = new Barn();
    private final FarmingCycle cycle = new FarmingCycle();

    @BeforeEach
    void barnFixture() {
        barn.setId(1L);
        barn.setName("Nhà B1");
        barn.setStatus(BarnStatus.INACTIVE);
        ReflectionTestUtils.setField(service, "barnRepository", barns);
        when(barns.findByIdForUpdate(1L)).thenReturn(Optional.of(barn));
        when(cycles.saveAndFlush(any(FarmingCycle.class))).thenAnswer(call -> {
            FarmingCycle saved = call.getArgument(0);
            saved.setId(12L);
            return saved;
        });
    }

    @Nested
    @DisplayName("startCycle")
    class StartCycle {
        @ParameterizedTest(name = "startCycle / {0} — opens an empty barn")
        @CsvSource(value = {"UTCID01,0,NONE", "UTCID02,0,-1", "UTCID03,-1,-1"}, nullValues = "NONE")
        void opensCycle(String id, int startOffset, Integer hatchOffset) {
            var start = today.plusDays(startOffset);
            var hatch = hatchOffset == null ? null : today.plusDays(hatchOffset);

            var result = service.start(1L, new StartCycleRequest(start, hatch, null));

            assertAll(
                    () -> assertEquals(1, result.cycleNumber()),
                    () -> assertEquals(start, result.startDate()),
                    () -> assertEquals(hatch, result.hatchDate()),
                    () -> assertEquals(0, result.currentQuantity()),
                    () -> assertEquals(CycleStatus.ACTIVE, result.status()),
                    () -> assertEquals(BarnStatus.ACTIVE, barn.getStatus()));
        }

        @ParameterizedTest(name = "startCycle / {0} — rejects invalid dates")
        @CsvSource(value = {"UTCID04,-1,0,CYCLE_HATCH_AFTER_START", "UTCID05,1,NONE,CYCLE_FUTURE_DATE"},
                nullValues = "NONE")
        void rejectsInvalidStartDates(String id, int startOffset, Integer hatchOffset, String code) {
            var hatch = hatchOffset == null ? null : today.plusDays(hatchOffset);

            var error = assertThrows(BadRequestException.class,
                    () -> service.start(1L, new StartCycleRequest(today.plusDays(startOffset), hatch, null)));

            assertEquals(code, error.getErrorCode());
            assertEquals(BarnStatus.INACTIVE, barn.getStatus());
            verify(cycles, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("startCycle / UTCID06 — rejects a second active cycle in the same barn")
        void rejectsOccupiedBarn() {
            when(cycles.findFirstByBarnIdAndStatus(1L, CycleStatus.ACTIVE)).thenReturn(Optional.of(cycle));

            var error = assertThrows(ConflictException.class,
                    () -> service.start(1L, new StartCycleRequest(today, null, null)));

            assertEquals("CYCLE_ALREADY_ACTIVE", error.getErrorCode());
            verify(cycles, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("closeCycle")
    class CloseCycle {
        @ParameterizedTest(name = "closeCycle / {0} — closes on an allowed date")
        @CsvSource(value = {"UTCID01,0,-2", "UTCID02,-10,NONE", "UTCID05,-2,-2"}, nullValues = "NONE")
        void closesCycle(String id, int endOffset, Integer latestMovementOffset) {
            prepareCycle(CycleStatus.ACTIVE, 0, latestMovementOffset);
            var end = today.plusDays(endOffset);

            var result = service.close(12L, new CloseCycleRequest(end, null));

            assertAll(
                    () -> assertEquals(end, result.endDate()),
                    () -> assertEquals(CycleStatus.CLOSED, result.status()),
                    () -> assertEquals(BarnStatus.INACTIVE, barn.getStatus()),
                    () -> assertEquals(0, barn.getCurrentQuantity()));
        }

        @ParameterizedTest(name = "closeCycle / {0} — rejects a date outside the permitted range")
        @CsvSource(value = {"UTCID03,-11,NONE", "UTCID04,1,NONE", "UTCID06,-9,0"}, nullValues = "NONE")
        void rejectsInvalidEndDates(String id, int endOffset, Integer latestMovementOffset) {
            prepareCycle(CycleStatus.ACTIVE, 0, latestMovementOffset);

            var error = assertThrows(BadRequestException.class,
                    () -> service.close(12L, new CloseCycleRequest(today.plusDays(endOffset), null)));

            assertEquals("CYCLE_END_DATE", error.getErrorCode());
            assertEquals(CycleStatus.ACTIVE, cycle.getStatus());
            verify(cycles, never()).saveAndFlush(any());
        }

        @ParameterizedTest(name = "closeCycle / {0} — cycle cannot be closed")
        @CsvSource({"UTCID07,ACTIVE,1,CYCLE_HAS_ANIMALS", "UTCID08,CLOSED,0,CYCLE_CLOSED"})
        void rejectsClosedOrOccupiedCycle(String id, CycleStatus status, int flockCount, String code) {
            prepareCycle(status, flockCount, null);

            var error = assertThrows(ConflictException.class,
                    () -> service.close(12L, new CloseCycleRequest(today, null)));

            assertEquals(code, error.getErrorCode());
            assertEquals(status, cycle.getStatus());
            verify(cycles, never()).saveAndFlush(any());
        }
    }

    private void prepareCycle(CycleStatus status, int remaining, Integer latestMovementOffset) {
        cycle.setId(12L);
        cycle.setCycleNumber(1);
        cycle.setStartDate(today.minusDays(10));
        cycle.setStatus(status);
        cycle.setBarn(barn);
        barn.setStatus(BarnStatus.ACTIVE);
        barn.setCurrentQuantity(remaining);
        when(cycles.findById(12L)).thenReturn(Optional.of(cycle));
        if (remaining > 0) {
            var flock = new Flock();
            flock.setQuantity(remaining);
            when(flocks.findAllByCycleIdOrderByImportDateAscIdAsc(12L)).thenReturn(List.of(flock));
        }
        if (latestMovementOffset != null) {
            when(movements.lastMovementDate(12L)).thenReturn(today.plusDays(latestMovementOffset));
        }
    }
}
