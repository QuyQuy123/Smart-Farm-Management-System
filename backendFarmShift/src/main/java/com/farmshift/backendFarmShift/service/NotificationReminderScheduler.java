package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.security.RoleNames;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Bộ lập lịch gửi thông báo đẩy cho:
 * <ul>
 *   <li>{@code TASK_VACCINE}: nhắc việc được giao trước giờ hẹn 30 phút và nhắc lịch tiêm phòng vắc-xin trong ngày.</li>
 *   <li>{@code DEBT_OVERDUE}: nhắc công nợ mua hàng và công nợ bán gà quá hạn từ 7 ngày trở lên.</li>
 * </ul>
 * Mỗi mục chỉ gửi tối đa một lần mỗi ngày (chống lặp trong RAM).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationReminderScheduler {
    static final int TASK_LEAD_MINUTES = 30;
    static final int DEBT_OVERDUE_DAYS = 7;
    private static final LocalTime VACCINE_REMINDER_START = LocalTime.of(6, 0);

    private final WorkTaskRepository workTaskRepository;
    private final WorkTaskCheckRepository workTaskCheckRepository;
    private final FarmingCycleRepository farmingCycleRepository;
    private final FlockRepository flockRepository;
    private final FarmingProgramStepRepository programStepRepository;
    private final DailyTaskLogRepository dailyTaskLogRepository;
    private final PurchaseInvoiceRepository purchaseInvoiceRepository;
    private final SalesOrderRepository salesOrderRepository;
    private final AccountRepository accountRepository;
    private final BarnResponsibilityService barnResponsibilityService;
    private final WebPushService webPushService;

    private final ConcurrentHashMap<String, LocalDate> sentKeys = new ConcurrentHashMap<>();

    @Scheduled(fixedDelayString = "${app.notifications.task-check-ms:60000}", initialDelayString = "30000")
    @Transactional(readOnly = true)
    public void scheduledTaskAndVaccineCheck() {
        checkTaskAndVaccineReminders(LocalDateTime.now(CycleService.VN_ZONE));
    }

    @Scheduled(cron = "${app.notifications.debt-cron:0 0 8 * * *}", zone = "Asia/Bangkok")
    @Transactional(readOnly = true)
    public void scheduledDebtOverdueCheck() {
        checkOverdueDebtReminders(LocalDate.now(CycleService.VN_ZONE));
    }

    void checkTaskAndVaccineReminders(LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        LocalTime nowTime = now.toLocalTime();
        purgeStaleKeys(today);

        List<Account> owners = accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_OWNER);

        checkUpcomingWorkTasks(today, nowTime, owners);
        if (!nowTime.isBefore(VACCINE_REMINDER_START)) {
            checkTodayVaccineReminders(today, owners);
        }
    }

    private void checkUpcomingWorkTasks(LocalDate today, LocalTime nowTime, List<Account> owners) {
        List<WorkTask> activeTasks = workTaskRepository.findActiveOn(today);
        if (activeTasks.isEmpty()) return;

        List<WorkTask> dueSoon = activeTasks.stream()
                .filter(task -> task.getDueTime() != null)
                .filter(task -> {
                    long minutesUntil = Duration.between(nowTime, task.getDueTime()).toMinutes();
                    return minutesUntil >= 0 && minutesUntil <= TASK_LEAD_MINUTES;
                })
                .toList();
        if (dueSoon.isEmpty()) return;

        List<Long> taskIds = dueSoon.stream().map(WorkTask::getId).toList();
        Set<Long> doneTaskIds = workTaskCheckRepository.findAllByTaskIdInAndCheckDate(taskIds, today).stream()
                .map(check -> check.getTask().getId())
                .collect(Collectors.toSet());

        for (WorkTask task : dueSoon) {
            if (doneTaskIds.contains(task.getId())) continue;
            String dedupeKey = "task:" + task.getId() + ":" + today;
            if (!markSent(dedupeKey, today)) continue;

            List<Account> recipients = new ArrayList<>(owners);
            if (task.getAssignee() != null) {
                recipients.add(task.getAssignee());
            }
            String barnName = task.getBarn() != null ? task.getBarn().getName() : "Chuồng nuôi";
            String timeText = String.format("%02d:%02d", task.getDueTime().getHour(), task.getDueTime().getMinute());
            String title = "Nhắc việc chuồng " + barnName + " lúc " + timeText;
            String body = task.getTitle() + " đến hạn lúc " + timeText + ".";
            String url = task.getBarn() != null ? "/today-tasks?barn=" + task.getBarn().getId() : "/today-tasks";
            webPushService.sendTaskVaccineReminder(recipients, title, body, "work-task-" + task.getId() + "-" + today, url);
        }
    }

    private void checkTodayVaccineReminders(LocalDate today, List<Account> owners) {
        List<FarmingCycle> activeCycles = farmingCycleRepository.findAllWithBarnAndAreaByStatus(CycleStatus.ACTIVE);
        if (activeCycles.isEmpty()) return;

        List<Long> cycleIds = activeCycles.stream().map(FarmingCycle::getId).toList();
        Map<Long, List<Flock>> flocksByCycle = flockRepository.findByCycleIdInOrderByImportDateAscIdAsc(cycleIds).stream()
                .collect(Collectors.groupingBy(f -> f.getCycle().getId()));
        Map<Long, List<FarmingProgramStep>> vaccineStepsByProgram = programStepRepository
                .findAllByOrderByProgramIdAscDayFromAscIdAsc().stream()
                .filter(s -> s.getCategory() == ProgramStepCategory.VACCINE)
                .collect(Collectors.groupingBy(s -> s.getProgram().getId()));
        Map<Long, Set<String>> doneVaccineNamesByCycle = dailyTaskLogRepository
                .findAllByCycleIdInAndTaskDateBetween(cycleIds, today, today).stream()
                .filter(l -> l.getCategory() == ProgramStepCategory.VACCINE)
                .collect(Collectors.groupingBy(
                        l -> l.getCycle().getId(),
                        Collectors.mapping(l -> normalize(l.getTaskName()), Collectors.toSet())
                ));

        for (FarmingCycle cycle : activeCycles) {
            if (cycle.getHatchDate() == null) continue;
            long birdAge = ChronoUnit.DAYS.between(cycle.getHatchDate(), today) + 1;
            List<Flock> flocks = flocksByCycle.getOrDefault(cycle.getId(), List.of());
            Set<String> doneNames = doneVaccineNamesByCycle.getOrDefault(cycle.getId(), Set.of());

            Set<Long> seenProgramIds = new HashSet<>();
            for (Flock flock : flocks) {
                if (flock.getStatus() == FlockStatus.ARCHIVED || flock.getQuantity() <= 0) {
                    continue;
                }
                if (flock.getProgram() == null || !seenProgramIds.add(flock.getProgram().getId())) {
                    continue;
                }
                List<FarmingProgramStep> steps = vaccineStepsByProgram.getOrDefault(flock.getProgram().getId(), List.of());
                for (FarmingProgramStep step : steps) {
                    if (birdAge < step.getDayFrom() || birdAge > step.getDayTo()) continue;
                    if (doneNames.contains(normalize(step.getName()))) continue;

                    String dedupeKey = "vaccine:" + cycle.getId() + ":" + step.getId() + ":" + today;
                    if (!markSent(dedupeKey, today)) continue;

                    List<Account> recipients = new ArrayList<>(owners);
                    if (cycle.getBarn() != null && cycle.getBarn().getId() != null) {
                        recipients.addAll(barnResponsibilityService.workersOf(cycle.getBarn().getId()));
                    }
                    String barnName = cycle.getBarn() != null ? cycle.getBarn().getName() : "Chuồng nuôi";
                    String title = "Lịch tiêm phòng hôm nay · " + barnName;
                    String body = step.getName() + " (ngày tuổi " + birdAge + ").";
                    webPushService.sendTaskVaccineReminder(
                            recipients,
                            title,
                            body,
                            "vaccine-" + cycle.getId() + "-" + step.getId() + "-" + today,
                            "/today-tasks?cycle=" + cycle.getId()
                    );
                }
            }
        }
    }

    void checkOverdueDebtReminders(LocalDate today) {
        purgeStaleKeys(today);
        LocalDate cutoff = today.minusDays(DEBT_OVERDUE_DAYS);

        List<PurchaseInvoice> overduePurchases = purchaseInvoiceRepository.findByStockStatusNot("Đã hủy").stream()
                .filter(p -> p.getInvoiceDate() != null && !p.getInvoiceDate().isAfter(cutoff))
                .filter(p -> {
                    long total = p.getTotalAmount() == null ? 0L : p.getTotalAmount();
                    long paid = p.getPaidAmount() == null ? 0L : p.getPaidAmount();
                    return paid < total;
                })
                .toList();

        List<SalesOrder> overdueSales = salesOrderRepository.findUnpaidOrders().stream()
                .filter(o -> o.getDate() != null && !o.getDate().isAfter(cutoff))
                .toList();

        if (overduePurchases.isEmpty() && overdueSales.isEmpty()) return;
        String dedupeKey = "debt-overdue:" + today;
        if (!markSent(dedupeKey, today)) return;

        BigDecimal purchaseDebt = BigDecimal.ZERO;
        for (PurchaseInvoice p : overduePurchases) {
            long diff = (p.getTotalAmount() == null ? 0L : p.getTotalAmount())
                    - (p.getPaidAmount() == null ? 0L : p.getPaidAmount());
            purchaseDebt = purchaseDebt.add(BigDecimal.valueOf(Math.max(0L, diff)));
        }

        BigDecimal salesDebt = BigDecimal.ZERO;
        for (SalesOrder o : overdueSales) {
            BigDecimal total = o.getTotalAmount() == null ? BigDecimal.ZERO : o.getTotalAmount();
            BigDecimal paid = o.getPaidAmount() == null ? BigDecimal.ZERO : o.getPaidAmount();
            BigDecimal diff = total.subtract(paid);
            if (diff.signum() > 0) {
                salesDebt = salesDebt.add(diff);
            }
        }

        List<String> parts = new ArrayList<>();
        if (!overduePurchases.isEmpty()) {
            parts.add(overduePurchases.size() + " hóa đơn nhập nợ " + formatVnd(purchaseDebt));
        }
        if (!overdueSales.isEmpty()) {
            parts.add(overdueSales.size() + " đơn bán khách nợ " + formatVnd(salesDebt));
        }

        List<Account> recipients = new ArrayList<>();
        recipients.addAll(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.FARM_OWNER));
        recipients.addAll(accountRepository.findAllByRole_NameAndIsActiveTrueOrderByFullNameAsc(RoleNames.ACCOUNTANT));
        if (recipients.isEmpty()) return;

        String url = !overdueSales.isEmpty() && overduePurchases.isEmpty() ? "/sales" : "/purchases";
        webPushService.sendDebtOverdueReminder(
                recipients,
                "Cảnh báo công nợ quá hạn " + DEBT_OVERDUE_DAYS + " ngày",
                String.join("; ", parts) + ".",
                "debt-overdue-" + today,
                url
        );
        log.info("Sent overdue debt reminder for {} purchase invoices and {} sales orders",
                overduePurchases.size(), overdueSales.size());
    }

    private boolean markSent(String key, LocalDate today) {
        return sentKeys.putIfAbsent(key, today) == null;
    }

    private void purgeStaleKeys(LocalDate today) {
        sentKeys.entrySet().removeIf(entry -> entry.getValue().isBefore(today));
    }

    private static String normalize(String text) {
        return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
    }

    private static String formatVnd(BigDecimal amount) {
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"));
        return nf.format(amount.setScale(0, RoundingMode.HALF_UP)) + "đ";
    }
}
