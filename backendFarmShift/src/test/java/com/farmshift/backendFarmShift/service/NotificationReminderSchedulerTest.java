package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.dto.response.PushPayloadDto;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.security.RoleNames;
import com.farmshift.backendFarmShift.service.WebPushService.NotificationCategory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationReminderSchedulerTest {

    @Mock private WorkTaskRepository workTaskRepository;
    @Mock private WorkTaskCheckRepository workTaskCheckRepository;
    @Mock private FarmingCycleRepository cycleRepository;
    @Mock private FlockRepository flockRepository;
    @Mock private FarmingProgramRepository programRepository;
    @Mock private BarnResponsibilityService barnResponsibilityService;
    @Mock private PurchaseInvoiceRepository purchaseInvoiceRepository;
    @Mock private SalesOrderRepository salesOrderRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private WebPushService webPushService;

    @InjectMocks private NotificationReminderScheduler scheduler;

    private Account owner;
    private Account accountant;
    private Account worker;
    private Barn barn;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        today = LocalDate.of(2026, 12, 21);

        Role ownerRole = new Role();
        ownerRole.setName(RoleNames.FARM_OWNER);
        owner = new Account();
        owner.setId(1L);
        owner.setEmail("owner@farm.test");
        owner.setRole(ownerRole);
        owner.setIsActive(true);

        Role accRole = new Role();
        accRole.setName(RoleNames.ACCOUNTANT);
        accountant = new Account();
        accountant.setId(2L);
        accountant.setEmail("acc@farm.test");
        accountant.setRole(accRole);
        accountant.setIsActive(true);

        Role workerRole = new Role();
        workerRole.setName(RoleNames.FARM_WORKER);
        worker = new Account();
        worker.setId(3L);
        worker.setEmail("worker@farm.test");
        worker.setRole(workerRole);
        worker.setIsActive(true);

        barn = new Barn();
        barn.setId(10L);
        barn.setName("Nhà A1");
    }

    @Test
    void upcomingWorkTaskSendsOnceAndSkipsCompletedTasks() {
        WorkTask dueSoon = new WorkTask();
        dueSoon.setId(101L);
        dueSoon.setTitle("Rửa máng ăn");
        dueSoon.setBarn(barn);
        dueSoon.setAssignee(worker);
        dueSoon.setDueTime(LocalTime.of(8, 20));

        WorkTask completed = new WorkTask();
        completed.setId(102L);
        completed.setTitle("Kiểm tra nước");
        completed.setBarn(barn);
        completed.setAssignee(worker);
        completed.setDueTime(LocalTime.of(8, 15));

        WorkTaskCheck check = new WorkTaskCheck();
        check.setTask(completed);
        check.setCheckDate(today);

        when(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_OWNER))
                .thenReturn(List.of(owner));
        when(workTaskRepository.findActiveOn(today)).thenReturn(List.of(dueSoon, completed));
        when(workTaskCheckRepository.findAllByTaskIdInAndCheckDate(List.of(101L, 102L), today))
                .thenReturn(List.of(check));
        when(cycleRepository.findAllWithBarnAndAreaByStatus(CycleStatus.ACTIVE)).thenReturn(List.of());

        int firstRun = scheduler.dispatchTaskAndVaccineReminders(today, LocalTime.of(8, 0));
        int secondRun = scheduler.dispatchTaskAndVaccineReminders(today, LocalTime.of(8, 5));

        assertEquals(1, firstRun);
        assertEquals(0, secondRun);

        verify(webPushService, times(1)).sendToAccounts(
                anyCollection(),
                argThat(p -> p.title().contains("Rửa máng ăn") && p.url().equals("/today-tasks")),
                eq(NotificationCategory.TASK_VACCINE)
        );
    }

    @Test
    void dailyVaccineReminderTargetsAssignedWorkersAndOwners() {
        FarmingCycle cycle = new FarmingCycle();
        cycle.setId(20L);
        cycle.setBarn(barn);
        cycle.setStatus(CycleStatus.ACTIVE);

        FarmingProgramStep vaccineStep = new FarmingProgramStep();
        vaccineStep.setId(301L);
        vaccineStep.setCategory(ProgramStepCategory.VACCINE);
        vaccineStep.setName("Lasota nhỏ mắt");
        vaccineStep.setDayFrom(5);
        vaccineStep.setDayTo(7);

        FarmingProgram program = new FarmingProgram();
        program.setId(50L);
        program.setSteps(List.of(vaccineStep));

        Flock flock = new Flock();
        flock.setId(40L);
        flock.setCycle(cycle);
        flock.setProgram(program);
        flock.setStatus(FlockStatus.ACTIVE);
        flock.setQuantity(1000);
        flock.setAgeAtImport(1);
        flock.setImportDate(today.minusDays(5)); // ageOn = 6

        when(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_OWNER))
                .thenReturn(List.of(owner));
        when(workTaskRepository.findActiveOn(today)).thenReturn(List.of());
        when(cycleRepository.findAllWithBarnAndAreaByStatus(CycleStatus.ACTIVE)).thenReturn(List.of(cycle));
        when(flockRepository.findByCycleIdInOrderByImportDateAscIdAsc(List.of(20L))).thenReturn(List.of(flock));
        when(programRepository.findAllWithStepsByIdIn(anySet())).thenReturn(List.of(program));
        when(barnResponsibilityService.effectiveByBarn()).thenReturn(Map.of(10L, List.of(worker)));

        int sent = scheduler.dispatchTaskAndVaccineReminders(today, LocalTime.of(7, 5));

        assertEquals(1, sent);
        verify(webPushService, times(1)).sendToAccounts(
                argThat(list -> list.contains(worker) && list.contains(owner)),
                argThat(p -> p.body().contains("Lasota nhỏ mắt") && p.body().contains("ngày tuổi 6")),
                eq(NotificationCategory.TASK_VACCINE)
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void overdueDebtReminderTargetsOnlyOwnersAndAccountants() {
        LocalDate cutoff = today.minusDays(7);
        when(purchaseInvoiceRepository.countOverdueDebt(cutoff)).thenReturn(2L);
        when(purchaseInvoiceRepository.sumOverdueDebt(cutoff)).thenReturn(5_000_000L);
        when(salesOrderRepository.countOverdueOrders(cutoff)).thenReturn(1L);
        when(salesOrderRepository.sumOverdueOrders(cutoff)).thenReturn(BigDecimal.valueOf(3_000_000L));
        when(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_OWNER))
                .thenReturn(List.of(owner));
        when(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.ACCOUNTANT))
                .thenReturn(List.of(accountant));

        int firstRun = scheduler.dispatchOverdueDebtReminders(today);
        int secondRun = scheduler.dispatchOverdueDebtReminders(today);

        assertEquals(1, firstRun);
        assertEquals(0, secondRun);

        ArgumentCaptor<Collection<Account>> recipientsCaptor = ArgumentCaptor.forClass(Collection.class);
        ArgumentCaptor<PushPayloadDto> payloadCaptor = ArgumentCaptor.forClass(PushPayloadDto.class);
        verify(webPushService, times(1)).sendToAccounts(
                recipientsCaptor.capture(),
                payloadCaptor.capture(),
                eq(NotificationCategory.DEBT_OVERDUE)
        );
        assertTrue(recipientsCaptor.getValue().contains(owner));
        assertTrue(recipientsCaptor.getValue().contains(accountant));
        assertFalse(recipientsCaptor.getValue().contains(worker));
        assertTrue(payloadCaptor.getValue().body().contains("2 hóa đơn nhập"));
        assertTrue(payloadCaptor.getValue().body().contains("1 đơn bán"));
    }

    @Test
    void overdueDebtReminderSkipsWhenNoOverdueRecords() {
        LocalDate cutoff = today.minusDays(7);
        when(purchaseInvoiceRepository.countOverdueDebt(cutoff)).thenReturn(0L);
        when(salesOrderRepository.countOverdueOrders(cutoff)).thenReturn(0L);

        int sent = scheduler.dispatchOverdueDebtReminders(today);

        assertEquals(0, sent);
        verifyNoInteractions(webPushService);
    }
}
