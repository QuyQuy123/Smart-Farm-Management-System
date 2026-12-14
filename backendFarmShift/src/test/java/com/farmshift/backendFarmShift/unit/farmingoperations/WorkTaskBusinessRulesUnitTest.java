package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.WorkTaskRequest;
import com.farmshift.backendFarmShift.entity.Account;
import com.farmshift.backendFarmShift.entity.Barn;
import com.farmshift.backendFarmShift.entity.WorkTask;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorkTaskBusinessRulesUnitTest {
    private final BarnRepository barns = mock(BarnRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final FarmingCycleRepository cycles = mock(FarmingCycleRepository.class);
    private final BarnResponsibilityService responsibilities = mock(BarnResponsibilityService.class);
    private final WorkTaskRepository tasks = mock(WorkTaskRepository.class);
    private final WorkTaskCheckRepository checks = mock(WorkTaskCheckRepository.class);
    private final BarnService barnService = new BarnService(barns, mock(FarmAreaService.class), cycles,
            mock(BarnWorkerRepository.class), tasks, checks, responsibilities);
    private final WorkAssignmentService service = new WorkAssignmentService(
            barns, barnService, accounts, cycles, responsibilities, tasks, checks);
    private final LocalDate today = LocalDate.now(CycleService.VN_ZONE);

    @BeforeEach
    void activeAssignment() {
        var barn = new Barn();
        barn.setId(1L);
        barn.setName("Nhà B1");
        var worker = new Account();
        worker.setId(2L);
        worker.setEmail("worker@example.test");
        worker.setFullName("Nguyễn Văn Ba");
        when(barns.findById(1L)).thenReturn(Optional.of(barn));
        when(accounts.findById(2L)).thenReturn(Optional.of(worker));
        when(responsibilities.isWorkerOfBarn(worker.getEmail(), 1L)).thenReturn(true);

        var existing = new WorkTask();
        existing.setId(3L);
        existing.setBarn(barn);
        existing.setAssignee(worker);
        existing.setStartDate(today);
        existing.setEndDate(today);
        when(tasks.findById(3L)).thenReturn(Optional.of(existing));
        when(tasks.saveAndFlush(any(WorkTask.class))).thenAnswer(call -> call.getArgument(0));
    }

    @ParameterizedTest(name = "{0} / {1} — saves the assignment and its effective dates")
    @CsvSource(value = {"createWorkTask,UTCID01,08:00,0,NONE",
            "createWorkTask,UTCID03,08:42,0,1", "createWorkTask,UTCID06,08:00,1,5",
            "updateWorkTask,UTCID01,08:00,0,NONE",
            "updateWorkTask,UTCID03,08:42,0,1", "updateWorkTask,UTCID06,08:00,1,5"}, nullValues = "NONE")
    void savesAssignment(String sheet, String id, String time, int start, Integer end) {
        var request = request(start, end, LocalTime.parse(time));

        var result = "updateWorkTask".equals(sheet) ? service.update(3L, request) : service.create(request, "owner");

        assertEquals(request.title(), result.title());
        assertEquals(request.startDate(), result.startDate());
        assertEquals(end == null ? request.startDate() : request.endDate(), result.endDate());
        assertEquals(request.dueTime(), result.dueTime());
        assertEquals(2L, result.assignee().id());
        verify(tasks).saveAndFlush(any(WorkTask.class));
    }

    @ParameterizedTest(name = "{0} / {1} — rejects an expired or reversed assignment range")
    @CsvSource({"createWorkTask,UTCID04,-3,-1", "createWorkTask,UTCID08,5,3",
            "createWorkTask,UTCID07,-17,-11", "updateWorkTask,UTCID04,-3,-1",
            "updateWorkTask,UTCID07,-17,-11", "updateWorkTask,UTCID08,5,3"})
    void rejectsInvalidRange(String sheet, String id, int start, int end) {
        var request = request(start, end, LocalTime.of(8, 0));
        var error = assertThrows(BadRequestException.class, () -> {
            if ("updateWorkTask".equals(sheet)) service.update(3L, request);
            else service.create(request, "owner");
        });

        assertEquals("WORK_TASK_DATE_RANGE", error.getErrorCode());
        verify(tasks, never()).saveAndFlush(any());
    }

    private WorkTaskRequest request(int startOffset, Integer endOffset, LocalTime time) {
        return new WorkTaskRequest(1L, 2L, "Cho gà ăn cám", null, today.plusDays(startOffset),
                endOffset == null ? null : today.plusDays(endOffset), time);
    }
}
