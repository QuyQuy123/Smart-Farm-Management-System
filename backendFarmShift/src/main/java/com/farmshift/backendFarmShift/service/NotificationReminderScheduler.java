package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.dto.response.PushPayloadDto;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.security.RoleNames;
import com.farmshift.backendFarmShift.service.WebPushService.NotificationCategory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Bộ lập lịch gửi nhắc việc/vắc-xin và công nợ quá hạn qua Web Push.
 * Từng người nhận được lọc tự động theo tùy chọn lưu trong DB (notify_task_vaccine, notify_debt_overdue)
 * và vai trò (công nhân không bao giờ nhận nhắc công nợ).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationReminderScheduler {

    private static final int TASK_LEAD_MINUTES = 30;
    private static final int DEBT_OVERDUE_DAYS = 7;
    private static final LocalTime VACCINE_REMINDER_START = LocalTime.of(7, 0);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final WorkTaskRepository workTaskRepository;
    private final WorkTaskCheckRepository workTaskCheckRepository;
    private final FarmingCycleRepository cycleRepository;
    private final FlockRepository flockRepository;
    private final FarmingProgramRepository programRepository;
    private final BarnResponsibilityService barnResponsibilityService;
    private final PurchaseInvoiceRepository purchaseInvoiceRepository;
    private final SalesOrderRepository salesOrderRepository;
    private final AccountRepository accountRepository;
    private final WebPushService webPushService;

    private final Set<String> sentKeys = ConcurrentHashMap.newKeySet();
    private volatile LocalDate lastPrunedDate;

    @Scheduled(cron = "0 */5 * * * *", zone = "Asia/Bangkok")
    @Transactional(readOnly = true)
    public void scheduledTaskAndVaccineReminders() {
        dispatchTaskAndVaccineReminders(LocalDate.now(CycleService.VN_ZONE), LocalTime.now(CycleService.VN_ZONE));
    }

    @Scheduled(cron = "0 0 8 * * *", zone = "Asia/Bangkok")
    @Transactional(readOnly = true)
    public void scheduledOverdueDebtReminders() {
        dispatchOverdueDebtReminders(LocalDate.now(CycleService.VN_ZONE));
    }

    public int dispatchTaskAndVaccineReminders(LocalDate today, LocalTime now) {
        pruneOldKeys(today);
        int dispatched = 0;
        List<Account> owners = accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_OWNER);

        dispatched += sendUpcomingWorkTasks(today, now, owners);
        if (!now.isBefore(VACCINE_REMINDER_START)) {
            dispatched += sendDailyVaccineReminders(today, owners);
        }
        return dispatched;
    }

    public int dispatchOverdueDebtReminders(LocalDate today) {
        pruneOldKeys(today);
        String dedupKey = key(today, "debt-overdue");
        if (sentKeys.contains(dedupKey)) {
            return 0;
        }

        LocalDate cutoffDate = today.minusDays(DEBT_OVERDUE_DAYS);
        long supplierCount = purchaseInvoiceRepository.countOverdueDebt(cutoffDate);
        long customerCount = salesOrderRepository.countOverdueOrders(cutoffDate);
        if (supplierCount == 0 && customerCount == 0) {
            return 0;
        }

        Long supplierAmount = supplierCount > 0 ? purchaseInvoiceRepository.sumOverdueDebt(cutoffDate) : 0L;
        BigDecimal customerAmount = customerCount > 0 ? salesOrderRepository.sumOverdueOrders(cutoffDate) : BigDecimal.ZERO;

        List<Account> recipients = new ArrayList<>();
        recipients.addAll(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_OWNER));
        recipients.addAll(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.ACCOUNTANT));
        if (recipients.isEmpty()) {
            return 0;
        }

        StringBuilder body = new StringBuilder();
        if (supplierCount > 0) {
            body.append(supplierCount).append(" hóa đơn nhập (").append(formatVnd(BigDecimal.valueOf(supplierAmount != null ? supplierAmount : 0L))).append(")");
        }
        if (customerCount > 0) {
            if (!body.isEmpty()) body.append(" · ");
            body.append(customerCount).append(" đơn bán (").append(formatVnd(customerAmount != null ? customerAmount : BigDecimal.ZERO)).append(")");
        }
        body.append(" quá hạn ").append(DEBT_OVERDUE_DAYS).append(" ngày.");

        PushPayloadDto payload = PushPayloadDto.of(
                "Nhắc công nợ quá hạn",
                body.toString(),
                "debt-overdue-" + today,
                supplierCount > 0 ? "/purchases" : "/sales",
                "WARNING"
        );
        webPushService.sendToAccounts(recipients, payload, NotificationCategory.DEBT_OVERDUE);
        sentKeys.add(dedupKey);
        log.info("Dispatched overdue debt reminder: supplierCount={}, customerCount={}", supplierCount, customerCount);
        return 1;
    }

    private int sendUpcomingWorkTasks(LocalDate today, LocalTime now, List<Account> owners) {
        List<WorkTask> activeTasks = workTaskRepository.findActiveOn(today);
        if (activeTasks.isEmpty()) {
            return 0;
        }

        List<Long> taskIds = activeTasks.stream().map(WorkTask::getId).toList();
        Set<Long> completedIds = workTaskCheckRepository.findAllByTaskIdInAndCheckDate(taskIds, today).stream()
                .map(check -> check.getTask().getId())
                .collect(Collectors.toSet());

        LocalTime windowEnd = now.plusMinutes(TASK_LEAD_MINUTES);
        int sent = 0;

        for (WorkTask task : activeTasks) {
            if (task.getDueTime() == null || completedIds.contains(task.getId())) {
                continue;
            }
            boolean inWindow = !task.getDueTime().isBefore(now) && !task.getDueTime().isAfter(windowEnd);
            if (!inWindow) {
                continue;
            }
            String dedupKey = key(today, "work:" + task.getId());
            if (!sentKeys.add(dedupKey)) {
                continue;
            }

            List<Account> recipients = new ArrayList<>();
            if (task.getAssignee() != null) {
                recipients.add(task.getAssignee());
            }
            recipients.addAll(owners);

            String barnName = task.getBarn() != null ? task.getBarn().getName() : "chuồng";
            String title = "Sắp đến giờ: " + task.getTitle();
            String body = barnName + " · " + task.getDueTime().format(TIME_FMT);
            PushPayloadDto payload = PushPayloadDto.of(
                    title,
                    body,
                    "work-task-" + task.getId() + "-" + today,
                    "/today-tasks",
                    "INFO"
            );
            webPushService.sendToAccounts(recipients, payload, NotificationCategory.TASK_VACCINE);
            sent++;
        }
        return sent;
    }

    private int sendDailyVaccineReminders(LocalDate today, List<Account> owners) {
        List<FarmingCycle> activeCycles = cycleRepository.findAllWithBarnAndAreaByStatus(CycleStatus.ACTIVE);
        if (activeCycles.isEmpty()) {
            return 0;
        }

        List<Long> cycleIds = activeCycles.stream().map(FarmingCycle::getId).toList();
        List<Flock> allFlocks = flockRepository.findByCycleIdInOrderByImportDateAscIdAsc(cycleIds);
        if (allFlocks.isEmpty()) {
            return 0;
        }

        Set<Long> programIds = allFlocks.stream()
                .map(Flock::getProgram)
                .filter(Objects::nonNull)
                .map(FarmingProgram::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (programIds.isEmpty()) {
            return 0;
        }

        Map<Long, FarmingProgram> programsById = programRepository.findAllWithStepsByIdIn(programIds).stream()
                .collect(Collectors.toMap(FarmingProgram::getId, p -> p));
        Map<Long, List<Flock>> flocksByCycle = allFlocks.stream()
                .collect(Collectors.groupingBy(f -> f.getCycle().getId()));
        Map<Long, List<Account>> workersByBarn = barnResponsibilityService.effectiveByBarn();

        int sent = 0;
        for (FarmingCycle cycle : activeCycles) {
            List<Flock> flocks = flocksByCycle.getOrDefault(cycle.getId(), List.of());
            if (flocks.isEmpty() || cycle.getBarn() == null) {
                continue;
            }
            Long barnId = cycle.getBarn().getId();
            String barnName = cycle.getBarn().getName();

            for (Flock flock : flocks) {
                if (flock.getStatus() != FlockStatus.ACTIVE || flock.getQuantity() <= 0 || flock.getProgram() == null) {
                    continue;
                }
                FarmingProgram program = programsById.get(flock.getProgram().getId());
                if (program == null || program.getSteps() == null) {
                    continue;
                }
                int age = CycleService.ageOn(flock, today);
                for (FarmingProgramStep step : program.getSteps()) {
                    if (step.getCategory() != ProgramStepCategory.VACCINE) {
                        continue;
                    }
                    if (age < step.getDayFrom() || age > step.getDayTo()) {
                        continue;
                    }
                    String dedupKey = key(today, "vaccine:" + cycle.getId() + ":" + step.getId());
                    if (!sentKeys.add(dedupKey)) {
                        continue;
                    }

                    List<Account> recipients = new ArrayList<>();
                    recipients.addAll(workersByBarn.getOrDefault(barnId, List.of()));
                    recipients.addAll(owners);

                    PushPayloadDto payload = PushPayloadDto.of(
                            "Lịch vắc-xin hôm nay · " + barnName,
                            step.getName() + " (ngày tuổi " + age + ")",
                            "vaccine-" + cycle.getId() + "-" + step.getId() + "-" + today,
                            "/today-tasks",
                            "WARNING"
                    );
                    webPushService.sendToAccounts(recipients, payload, NotificationCategory.TASK_VACCINE);
                    sent++;
                }
            }
        }
        return sent;
    }

    private void pruneOldKeys(LocalDate today) {
        if (!today.equals(lastPrunedDate)) {
            String prefix = today + "|";
            sentKeys.removeIf(k -> !k.startsWith(prefix));
            lastPrunedDate = today;
        }
    }

    private static String key(LocalDate today, String suffix) {
        return today + "|" + suffix;
    }

    private static String formatVnd(BigDecimal amount) {
        NumberFormat nf = NumberFormat.getInstance(Locale.forLanguageTag("vi-VN"));
        nf.setMaximumFractionDigits(0);
        return nf.format(amount) + " đ";
    }
}
