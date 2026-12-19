package com.farmshift.backendFarmShift.unit.farmmanagement;

import com.farmshift.backendFarmShift.dto.request.AreaWorkerAssignmentsRequest;
import com.farmshift.backendFarmShift.entity.Account;
import com.farmshift.backendFarmShift.entity.Barn;
import com.farmshift.backendFarmShift.entity.FarmArea;
import com.farmshift.backendFarmShift.entity.Role;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.security.RoleNames;
import com.farmshift.backendFarmShift.service.BarnResponsibilityService;
import com.farmshift.backendFarmShift.service.CycleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("assignWorkersToArea")
class AreaWorkerAssignmentUnitTest {
    private final BarnRepository barns = mock(BarnRepository.class);
    private final FarmAreaRepository areas = mock(FarmAreaRepository.class);
    private final BarnWorkerRepository links = mock(BarnWorkerRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final WorkTaskRepository tasks = mock(WorkTaskRepository.class);
    private final BarnResponsibilityService service = new BarnResponsibilityService(
            barns, areas, links, accounts, tasks, mock(WarehouseCategoryRepository.class));
    private final FarmArea area = new FarmArea();
    private final LocalDate today = LocalDate.now(CycleService.VN_ZONE);
    private final Account current = worker(5L, "Dương Văn Hùng");
    private final Account replacement = worker(6L, "Lê Minh Tuấn");

    @BeforeEach
    void assignedBarn() {
        area.setId(1L);
        area.setName("Khu Mía Thịt");
        area.getWorkers().add(current);
        var barn = new Barn();
        barn.setId(2L);
        barn.setName("Nhà B1");
        barn.setArea(area);
        barn.setWorkersOverride(false);
        when(areas.findById(1L)).thenReturn(Optional.of(area));
        when(barns.findById(2L)).thenReturn(Optional.of(barn));
        when(barns.findAllByAreaIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(List.of(barn));
        availableWorkers(current, replacement);
    }

    @ParameterizedTest(name = "assignWorkersToArea / {0} — persists the selected workers")
    @CsvSource({"UTCID01,5,false", "UTCID02,5/6,false", "UTCID03,6,false", "UTCID04,NONE,false",
            "UTCID06,6,true"})
    void savesAssignment(String id, String selected, boolean endedYesterday) {
        List<Long> ids = workerIds(selected);
        if (endedYesterday) setTaskEnd(today.minusDays(1));

        service.assignArea(1L, new AreaWorkerAssignmentsRequest(ids, true, List.of()), "owner");

        assertEquals(ids, area.getWorkers().stream().map(Account::getId).toList());
        verify(areas).save(area);
    }

    @ParameterizedTest(name = "assignWorkersToArea / {0} — keeps the worker with unfinished tasks")
    @CsvSource({"UTCID05,6,0", "UTCID07,NONE,2"})
    void refusesRemovalWithCurrentOrFutureTask(String id, String selected, int endOffset) {
        setTaskEnd(today.plusDays(endOffset));

        var error = assertThrows(ConflictException.class, () -> service.assignArea(1L,
                new AreaWorkerAssignmentsRequest(workerIds(selected), true, List.of()), "owner"));

        assertEquals("WORKER_HAS_TASKS", error.getErrorCode());
        assertEquals(List.of(current), area.getWorkers());
        verify(areas, never()).save(any());
        verify(links, never()).deleteAllByBarnId(any());
    }

    @Test
    @DisplayName("assignWorkersToArea / UTCID08 — rejects a worker deactivated before save")
    void refusesDisabledWorker() {
        availableWorkers(current);

        var error = assertThrows(BadRequestException.class, () -> service.assignArea(1L,
                new AreaWorkerAssignmentsRequest(List.of(5L, 6L), true, List.of()), "owner"));

        assertEquals("WORKER_NOT_AVAILABLE", error.getErrorCode());
        assertEquals(List.of(current), area.getWorkers());
        verify(areas, never()).save(any());
    }

    private void setTaskEnd(LocalDate end) {
        when(tasks.existsByBarnIdAndAssigneeIdAndEndDateGreaterThanEqual(2L, 5L, today))
                .thenReturn(!end.isBefore(today));
    }

    private void availableWorkers(Account... workers) {
        when(accounts.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_WORKER))
                .thenReturn(List.of(workers));
    }

    private static List<Long> workerIds(String list) {
        return "NONE".equals(list) ? List.of() : Arrays.stream(list.split("/")).map(Long::valueOf).toList();
    }

    private static Account worker(long id, String name) {
        var account = new Account();
        account.setId(id);
        account.setFullName(name);
        account.setEmail("worker" + id + "@example.test");
        account.setIsActive(true);
        var role = new Role();
        role.setName(RoleNames.FARM_WORKER);
        account.setRole(role);
        return account;
    }
}
