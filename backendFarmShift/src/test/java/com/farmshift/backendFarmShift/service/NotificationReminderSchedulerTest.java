package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.security.RoleNames;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationReminderSchedulerTest {

    @Mock private WorkTaskRepository workTaskRepository;
    @Mock private WorkTaskCheckRepository workTaskCheckRepository;
    @Mock private FarmingCycleRepository farmingCycleRepository;
    @Mock private FlockRepository flockRepository;
    @Mock private FarmingProgramStepRepository programStepRepository;
    @Mock private DailyTaskLogRepository dailyTaskLogRepository;
    @Mock private PurchaseInvoiceRepository purchaseInvoiceRepository;
    @Mock private SalesOrderRepository salesOrderRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private BarnResponsibilityService barnResponsibilityService;
    @Mock private WebPushService webPushService;

    @InjectMocks
    private NotificationReminderScheduler scheduler;

    private Account owner;
    private Account accountant;
    private Account worker;
    private Barn barn;

    @BeforeEach
    void setUp() {
        Role ownerRole = new Role(); ownerRole.setName(RoleNames.FARM_OWNER);
        Role accRole = new Role(); accRole.setName(RoleNames.ACCOUNTANT);
        Role workerRole = new Role(); workerRole.setName(RoleNames.FARM_WORKER);

        owner = new Account(); owner.setId(1L); owner.setEmail("owner@farmshift.com"); owner.setRole(ownerRole); owner.setIsActive(true);
        accountant = new Account(); accountant.setId(2L); accountant.setEmail("ketoan@farmshift.com"); accountant.setRole(accRole); accountant.setIsActive(true);
        worker = new Account(); worker.setId(3L); worker.setEmail("worker@farmshift.com"); worker.setRole(workerRole); worker.setIsActive(true);

        barn = new Barn(); barn.setId(10L); barn.setName("Mía 1");
    }

    @Test
    void sendsUpcomingWorkTaskReminderOnceWithin30Minutes() {
        LocalDate today = LocalDate.of(2026, 12, 20);
        WorkTask task = new WorkTask();
        task.setId(5L);
        task.setBarn(barn);
        task.setAssignee(worker);
        task.setTitle("Kiểm tra quạt hút");
        task.setDueTime(LocalTime.of(8, 0));

        when(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_OWNER)).thenReturn(List.of(owner));
        when(workTaskRepository.findActiveOn(today)).thenReturn(List.of(task));
        when(workTaskCheckRepository.findAllByTaskIdInAndCheckDate(List.of(5L), today)).thenReturn(List.of());
        when(farmingCycleRepository.findAllWithBarnAndAreaByStatus(CycleStatus.ACTIVE)).thenReturn(List.of());

        scheduler.checkTaskAndVaccineReminders(LocalDateTime.of(today, LocalTime.of(7, 40)));
        scheduler.checkTaskAndVaccineReminders(LocalDateTime.of(today, LocalTime.of(7, 45)));

        verify(webPushService, times(1)).sendTaskVaccineReminder(
                argThat(list -> list.contains(owner) && list.contains(worker)),
                contains("Mía 1"),
                contains("Kiểm tra quạt hút"),
                eq("work-task-5-2026-12-20"),
                eq("/today-tasks?barn=10")
        );
    }

    @Test
    void skipsWorkTaskAlreadyChecked() {
        LocalDate today = LocalDate.of(2026, 12, 20);
        WorkTask task = new WorkTask();
        task.setId(6L);
        task.setBarn(barn);
        task.setAssignee(worker);
        task.setTitle("Vệ sinh máng");
        task.setDueTime(LocalTime.of(8, 0));
        WorkTaskCheck check = new WorkTaskCheck();
        check.setTask(task);

        when(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_OWNER)).thenReturn(List.of(owner));
        when(workTaskRepository.findActiveOn(today)).thenReturn(List.of(task));
        when(workTaskCheckRepository.findAllByTaskIdInAndCheckDate(List.of(6L), today)).thenReturn(List.of(check));
        when(farmingCycleRepository.findAllWithBarnAndAreaByStatus(CycleStatus.ACTIVE)).thenReturn(List.of());

        scheduler.checkTaskAndVaccineReminders(LocalDateTime.of(today, LocalTime.of(7, 45)));

        verify(webPushService, never()).sendTaskVaccineReminder(anyList(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void sendsVaccineReminderOnceWhenDueTodayAndNotLogged() {
        LocalDate today = LocalDate.of(2026, 12, 20);
        FarmingCycle cycle = new FarmingCycle();
        cycle.setId(1L);
        cycle.setBarn(barn);
        cycle.setHatchDate(today.minusDays(2)); // day 3
        cycle.setStatus(CycleStatus.ACTIVE);

        FarmingProgram program = new FarmingProgram();
        program.setId(2L);

        Flock flock = new Flock();
        flock.setId(3L);
        flock.setCycle(cycle);
        flock.setProgram(program);
        flock.setStatus(FlockStatus.ACTIVE);
        flock.setQuantity(1000);

        FarmingProgramStep step = new FarmingProgramStep();
        step.setId(9L);
        step.setProgram(program);
        step.setCategory(ProgramStepCategory.VACCINE);
        step.setName("Vắc-xin ND-IB");
        step.setDayFrom(3);
        step.setDayTo(3);

        when(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_OWNER)).thenReturn(List.of(owner));
        when(workTaskRepository.findActiveOn(today)).thenReturn(List.of());
        when(farmingCycleRepository.findAllWithBarnAndAreaByStatus(CycleStatus.ACTIVE)).thenReturn(List.of(cycle));
        when(flockRepository.findByCycleIdInOrderByImportDateAscIdAsc(List.of(1L))).thenReturn(List.of(flock));
        when(programStepRepository.findAllByOrderByProgramIdAscDayFromAscIdAsc()).thenReturn(List.of(step));
        when(dailyTaskLogRepository.findAllByCycleIdInAndTaskDateBetween(List.of(1L), today, today)).thenReturn(List.of());
        when(barnResponsibilityService.workersOf(10L)).thenReturn(List.of(worker));

        scheduler.checkTaskAndVaccineReminders(LocalDateTime.of(today, LocalTime.of(7, 0)));
        scheduler.checkTaskAndVaccineReminders(LocalDateTime.of(today, LocalTime.of(7, 1)));

        verify(webPushService, times(1)).sendTaskVaccineReminder(
                argThat(list -> list.contains(owner) && list.contains(worker)),
                contains("Lịch tiêm phòng"),
                contains("Vắc-xin ND-IB"),
                eq("vaccine-1-9-2026-12-20"),
                eq("/today-tasks?cycle=1")
        );
    }

    @Test
    void sendsOverdueDebtReminderOnlyForDebtsOlderThan7DaysToOwnerAndAccountant() {
        LocalDate today = LocalDate.of(2026, 12, 20);

        PurchaseInvoice overdueInvoice = new PurchaseInvoice();
        overdueInvoice.setInvoiceDate(today.minusDays(10));
        overdueInvoice.setTotalAmount(5_000_000L);
        overdueInvoice.setPaidAmount(2_000_000L);

        PurchaseInvoice recentInvoice = new PurchaseInvoice();
        recentInvoice.setInvoiceDate(today.minusDays(3));
        recentInvoice.setTotalAmount(9_000_000L);
        recentInvoice.setPaidAmount(0L);

        SalesOrder overdueSale = new SalesOrder();
        overdueSale.setDate(today.minusDays(8));
        overdueSale.setTotalAmount(new BigDecimal("10000000.00"));
        overdueSale.setPaidAmount(new BigDecimal("4000000.00"));

        when(purchaseInvoiceRepository.findByStockStatusNot("Đã hủy")).thenReturn(List.of(overdueInvoice, recentInvoice));
        when(salesOrderRepository.findUnpaidOrders()).thenReturn(List.of(overdueSale));
        when(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_OWNER)).thenReturn(List.of(owner));
        when(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.ACCOUNTANT)).thenReturn(List.of(accountant));

        scheduler.checkOverdueDebtReminders(today);
        scheduler.checkOverdueDebtReminders(today);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Account>> recipientsCaptor = ArgumentCaptor.forClass(List.class);
        verify(webPushService, times(1)).sendDebtOverdueReminder(
                recipientsCaptor.capture(),
                contains("7 ngày"),
                argThat(body -> body.contains("1 hóa đơn nhập nợ 3.000.000đ") && body.contains("1 đơn bán khách nợ 6.000.000đ")),
                eq("debt-overdue-2026-12-20"),
                anyString()
        );
        assertEquals(List.of(owner, accountant), recipientsCaptor.getValue());
    }
}
