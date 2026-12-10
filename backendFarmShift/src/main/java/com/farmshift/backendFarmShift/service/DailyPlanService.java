package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.dto.request.DailyTaskConfirmRequest;
import com.farmshift.backendFarmShift.dto.request.RoutineTaskCheckRequest;
import com.farmshift.backendFarmShift.dto.response.BarnDayPlan;
import com.farmshift.backendFarmShift.dto.response.DashboardResponse;
import com.farmshift.backendFarmShift.dto.response.OpenedFeedBalance;
import com.farmshift.backendFarmShift.dto.response.WorkBoard;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import com.farmshift.backendFarmShift.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

import static com.farmshift.backendFarmShift.service.CycleService.*;

/**
 * Phiếu việc hằng ngày theo chương trình nuôi. Chủ trại khai báo định mức cho 1 con; mỗi ngày hệ thống nhân với số con còn lại
 * của từng đàn (đã trừ hao hụt, xuất bán, chuyển đàn) và gộp theo chuồng. Công nhân chỉ bấm xác nhận; khi xác nhận cám,
 * thuốc, vắc-xin có gắn hàng hóa thì trừ tồn kho và ghi chi phí vào lứa trong cùng một giao dịch.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DailyPlanService {
    /** Lệch kế hoạch quá mức này phải ghi lý do: cám ±10%, thuốc và vắc-xin ±1% (chỉ chấp nhận sai số làm tròn). */
    private static final BigDecimal FEED_TOLERANCE = new BigDecimal("0.10");
    private static final BigDecimal DOSE_TOLERANCE = new BigDecimal("0.01");
    private static final List<ProgramStepCategory> ORDER = List.of(ProgramStepCategory.FEED, ProgramStepCategory.VACCINE,
            ProgramStepCategory.DRINKING_MEDICINE, ProgramStepCategory.MEDICINE, ProgramStepCategory.CARE_PROCEDURE,
            ProgramStepCategory.TEMPERATURE, ProgramStepCategory.WORK);

    private static boolean isMeasured(ProgramStepCategory category) {
        return category == ProgramStepCategory.FEED
                || category == ProgramStepCategory.MEDICINE
                || category == ProgramStepCategory.DRINKING_MEDICINE
                || category == ProgramStepCategory.VACCINE;
    }

    private final CycleService cycleService;
    private final FarmingCycleRepository cycleRepository;
    private final FlockRepository flockRepository;
    private final FlockMovementRepository movementRepository;
    private final DailyTaskLogRepository logRepository;
    private final InventoryItemRepository inventoryRepository;
    private final FeedRecordRepository feedRepository;
    private final CycleExpenseRepository expenseRepository;
    private final jakarta.persistence.EntityManager entityManager;
    private final WorkAssignmentService workAssignment;
    private final FarmService farmService;
    private final DailyStockSources stockSources;
    private final FarmingProgramRepository programRepository;
    private final CycleOpenedFeedRepository openedFeedRepository;
    private final BarnRoutineTaskCheckRepository routineCheckRepository;

    record DashboardPlanData(
            List<FarmingCycle> cycles,
            List<BarnDayPlan> todayPlans,
            List<DashboardResponse.DayTasks> history,
            Map<Long, List<Flock>> flocksByCycle,
            Map<Long, List<FlockMovement>> movementsByCycle
    ) { }

    private record PlanBatchContext(
            Map<Long, List<WorkBoard.WorkerRef>> workersByBarn,
            List<FarmingCycle> cycles,
            Map<Long, List<Flock>> flocksByCycle,
            Map<Long, FarmingProgram> programsById,
            Map<Long, List<FlockMovement>> movementsByCycle,
            Map<LocalDate, Map<Long, List<DailyTaskLog>>> logsByDateAndCycle,
            Map<LocalDate, Map<Long, List<WorkBoard.AssignedTask>>> assignedByDateAndBarn,
            Map<LocalDate, Map<Long, List<BarnRoutineTaskCheck>>> routineChecksByDateAndCycle,
            Map<Long, List<CycleOpenedFeed>> openedFeedsByCycle,
            List<InventoryItem> preloadedInventory,
            Map<Long, Set<Long>> barnStoreIds,
            LocalTime firstMeal,
            Map<String, String> namesByEmail
    ) { }

    /** Phiếu việc của mọi chuồng đang có lứa nuôi trong một ngày (mặc định hôm nay). */
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.view')")
    public List<BarnDayPlan> farm(LocalDate date, boolean canSeeFinance) {
        return farm(date, canSeeFinance, null);
    }

    /** workerEmail khác null: chỉ những chuồng công nhân đó phụ trách, và chỉ việc được giao cho họ. */
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.view')")
    public List<BarnDayPlan> farm(LocalDate date, boolean canSeeFinance, String workerEmail) {
        return farm(date, canSeeFinance, workerEmail, true);
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.view')")
    public List<BarnDayPlan> farm(LocalDate date, boolean canSeeFinance, String workerEmail, boolean resolveStock) {
        LocalDate day = date == null ? today() : date;
        PlanBatchContext ctx = loadPlanBatchContext(day, day, day, workerEmail, resolveStock, true);
        return buildPlansForDay(ctx, day, canSeeFinance, resolveStock);
    }

    DashboardPlanData dashboardPlanData(LocalDate today, boolean canSeeFinance, String workerEmail, int historyDays) {
        LocalDate from = today.minusDays(historyDays - 1);
        PlanBatchContext ctx = loadPlanBatchContext(today, from, today, workerEmail, true, true);
        List<BarnDayPlan> todayPlans = buildPlansForDay(ctx, today, canSeeFinance, true);
        List<DashboardResponse.DayTasks> history = buildTaskHistory(ctx, today, historyDays);
        Set<Long> activePlanCycleIds = new HashSet<>();
        for (BarnDayPlan plan : todayPlans) {
            activePlanCycleIds.add(plan.cycleId());
        }
        List<FarmingCycle> activePlanCycles = ctx.cycles().stream()
                .filter(cycle -> activePlanCycleIds.contains(cycle.getId()))
                .toList();
        return new DashboardPlanData(activePlanCycles, todayPlans, history, ctx.flocksByCycle(), ctx.movementsByCycle());
    }

    private PlanBatchContext loadPlanBatchContext(
            LocalDate filterStartCutoff, LocalDate rangeFrom, LocalDate rangeTo,
            String workerEmail, boolean resolveStock, boolean needTodayDetails) {
        Map<Long, List<WorkBoard.WorkerRef>> workersByBarn = workAssignment.workersByBarn();
        Set<Long> barns = workerEmail == null ? null : workerBarnIds(workerEmail, workersByBarn);
        List<FarmingCycle> cycles = cycleRepository.findAllWithBarnAndAreaByStatus(CycleStatus.ACTIVE).stream()
                .filter(cycle -> filterStartCutoff == null || !filterStartCutoff.isBefore(cycle.getStartDate()))
                .filter(cycle -> barns == null || barns.contains(cycle.getBarn().getId()))
                .sorted(Comparator.comparing((FarmingCycle cycle) -> cycle.getBarn().getArea().getName())
                        .thenComparing(cycle -> cycle.getBarn().getName()))
                .toList();
        if (cycles.isEmpty()) {
            return new PlanBatchContext(workersByBarn, List.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), null, null, null, Map.of());
        }

        List<Long> cycleIds = new ArrayList<>(cycles.size());
        Set<Long> barnIds = new LinkedHashSet<>();
        for (FarmingCycle cycle : cycles) {
            cycleIds.add(cycle.getId());
            barnIds.add(cycle.getBarn().getId());
        }

        Map<Long, List<Flock>> flocksByCycle = new HashMap<>();
        for (Flock f : flockRepository.findByCycleIdInOrderByImportDateAscIdAsc(cycleIds)) {
            if (f.getCycle() != null) {
                flocksByCycle.computeIfAbsent(f.getCycle().getId(), ignored -> new ArrayList<>()).add(f);
            }
        }
        Map<Long, FarmingProgram> programsById = preloadPrograms(flocksByCycle);

        Map<Long, List<FlockMovement>> movementsByCycle = new HashMap<>();
        for (FlockMovement m : movementRepository.findByFlock_Cycle_IdInOrderByMovementDateAscIdAsc(cycleIds)) {
            if (m.getFlock() != null && m.getFlock().getCycle() != null) {
                movementsByCycle.computeIfAbsent(m.getFlock().getCycle().getId(), ignored -> new ArrayList<>()).add(m);
            }
        }

        Map<LocalDate, Map<Long, List<DailyTaskLog>>> logsByDateAndCycle = new HashMap<>();
        List<String> doneEmails = new ArrayList<>();
        for (DailyTaskLog log : logRepository.findAllWithDetailsByCycleIdInAndTaskDateBetween(cycleIds, rangeFrom, rangeTo)) {
            logsByDateAndCycle.computeIfAbsent(log.getTaskDate(), ignored -> new HashMap<>())
                    .computeIfAbsent(log.getCycle().getId(), ignored -> new ArrayList<>())
                    .add(log);
            if (log.getDoneBy() != null) doneEmails.add(log.getDoneBy());
        }

        Map<LocalDate, Map<Long, List<WorkBoard.AssignedTask>>> assignedByDateAndBarn =
                workAssignment.tasksByBarnInRange(barnIds, rangeFrom, rangeTo, workerEmail);

        Map<LocalDate, Map<Long, List<BarnRoutineTaskCheck>>> routineChecksByDateAndCycle = new HashMap<>();
        for (BarnRoutineTaskCheck rc : routineCheckRepository.findAllByCycleIdInAndCheckDateBetween(cycleIds, rangeFrom, rangeTo)) {
            if (rc.getCycle() != null) {
                routineChecksByDateAndCycle.computeIfAbsent(rc.getCheckDate(), ignored -> new HashMap<>())
                        .computeIfAbsent(rc.getCycle().getId(), ignored -> new ArrayList<>())
                        .add(rc);
                if (rc.getDoneBy() != null) doneEmails.add(rc.getDoneBy());
            }
        }
        Map<String, String> namesByEmail = workAssignment.namesByEmail(doneEmails);

        Map<Long, List<CycleOpenedFeed>> openedFeedsByCycle = new HashMap<>();
        if (resolveStock) {
            for (CycleOpenedFeed opened : openedFeedRepository.findAllByCycleIdInOrderByIdAsc(cycleIds)) {
                if (opened.getCycle() != null && opened.getRemainingKg() != null && opened.getRemainingKg().signum() > 0) {
                    openedFeedsByCycle.computeIfAbsent(opened.getCycle().getId(), ignored -> new ArrayList<>()).add(opened);
                }
            }
        }

        List<InventoryItem> preloadedInventory = resolveStock
                ? inventoryRepository.findAllWithDetailsBy(Sort.by("createdAt", "id"))
                : null;
        Map<Long, Set<Long>> barnStoreIds = resolveStock ? stockSources.preloadBarnStoreIds(cycles) : null;
        LocalTime firstMeal = needTodayDetails ? farmService.firstMealTime() : null;

        return new PlanBatchContext(workersByBarn, cycles, flocksByCycle, programsById, movementsByCycle,
                logsByDateAndCycle, assignedByDateAndBarn, routineChecksByDateAndCycle, openedFeedsByCycle,
                preloadedInventory, barnStoreIds, firstMeal, namesByEmail);
    }

    private List<BarnDayPlan> buildPlansForDay(PlanBatchContext ctx, LocalDate day, boolean canSeeFinance, boolean resolveStock) {
        if (ctx.cycles().isEmpty()) {
            return List.of();
        }
        Map<Long, List<DailyTaskLog>> dayLogsByCycle = ctx.logsByDateAndCycle().getOrDefault(day, Map.of());
        Map<Long, List<WorkBoard.AssignedTask>> dayAssignedByBarn = ctx.assignedByDateAndBarn().getOrDefault(day, Map.of());
        Map<Long, List<BarnRoutineTaskCheck>> dayRoutineChecks = ctx.routineChecksByDateAndCycle().getOrDefault(day, Map.of());
        Map<String, BigDecimal> sharedAverages = resolveStock && canSeeFinance ? new HashMap<>() : null;
        List<BarnDayPlan> result = new ArrayList<>();
        for (FarmingCycle cycle : ctx.cycles()) {
            if (day.isBefore(cycle.getStartDate())) continue;
            Plan plan = computeWithData(
                    cycle, day, null, resolveStock, ctx.preloadedInventory(), ctx.barnStoreIds(),
                    ctx.flocksByCycle().getOrDefault(cycle.getId(), List.of()),
                    ctx.movementsByCycle().getOrDefault(cycle.getId(), List.of()),
                    ctx.programsById());
            BarnDayPlan mapped = responseWithData(
                    cycle, day, plan, canSeeFinance, resolveStock, sharedAverages, ctx.preloadedInventory(),
                    dayLogsByCycle.getOrDefault(cycle.getId(), List.of()),
                    ctx.workersByBarn().getOrDefault(cycle.getBarn().getId(), List.of()),
                    dayAssignedByBarn.getOrDefault(cycle.getBarn().getId(), List.of()),
                    ctx.openedFeedsByCycle().getOrDefault(cycle.getId(), List.of()),
                    dayRoutineChecks.getOrDefault(cycle.getId(), List.of()),
                    ctx.firstMeal(),
                    ctx.namesByEmail());
            if (!mapped.flocks().isEmpty() || !mapped.tasks().isEmpty() || !mapped.assignedTasks().isEmpty() || !mapped.routineTasks().isEmpty()) {
                result.add(mapped);
            }
        }
        return result;
    }

    private static Set<Long> workerBarnIds(String workerEmail, Map<Long, List<WorkBoard.WorkerRef>> workersByBarn) {
        Set<Long> ids = new HashSet<>();
        workersByBarn.forEach((barnId, workers) -> {
            if (workers.stream().anyMatch(w -> w.email() != null && w.email().equalsIgnoreCase(workerEmail))) {
                ids.add(barnId);
            }
        });
        return ids;
    }

    private Map<Long, FarmingProgram> preloadPrograms(Map<Long, List<Flock>> flocksByCycle) {
        Set<Long> programIds = new LinkedHashSet<>();
        for (List<Flock> flocks : flocksByCycle.values()) {
            for (Flock flock : flocks) {
                if (flock.getProgram() != null && flock.getProgram().getId() != null) {
                    programIds.add(flock.getProgram().getId());
                }
            }
        }
        if (programIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, FarmingProgram> map = new HashMap<>();
        for (FarmingProgram program : programRepository.findAllWithStepsByIdIn(programIds)) {
            map.put(program.getId(), program);
        }
        return map;
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.view')")
    public BarnDayPlan barn(Long cycleId, LocalDate date, boolean canSeeFinance) {
        return barn(cycleId, date, canSeeFinance, null);
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.view')")
    public BarnDayPlan barn(Long cycleId, LocalDate date, boolean canSeeFinance, String workerEmail) {
        FarmingCycle cycle = cycleService.find(cycleId);
        LocalDate day = date == null ? (cycle.getEndDate() != null ? cycle.getEndDate() : today()) : date;
        LocalDate last = cycle.getEndDate() != null ? cycle.getEndDate() : today();
        if (day.isBefore(cycle.getStartDate()) || (cycle.getEndDate() != null && day.isAfter(last))) {
            throw new BadRequestException("Ngày xem phiếu việc phải từ " + format(cycle.getStartDate()) + " đến " + format(last) + ".", "CYCLE_DATE_OUT_OF_RANGE");
        }
        return response(cycle, day, compute(cycle, day, workerEmail), canSeeFinance, workerEmail);
    }

    /** Lứa nuôi thuộc chuồng nào (để kiểm tra công nhân có phụ trách chuồng không). */
    public Long barnIdOf(Long cycleId) {
        return cycleService.find(cycleId).getBarn().getId();
    }

    /**
     * Xác nhận một việc đã làm. Để trống lượng thực tế là làm đúng kế hoạch. Cám, thuốc, vắc-xin có hàng hóa thì trừ kho
     * (vắc-xin làm tròn lên cả lọ) và ghi chi phí: cám vào nhật ký cám, thuốc / vắc-xin vào khoản chi "Thuốc & vắc-xin".
     */
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.check') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public BarnDayPlan confirm(Long cycleId, DailyTaskConfirmRequest request, String user, boolean canSeeFinance) {
        return confirm(cycleId, request, user, canSeeFinance, null);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.check') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public BarnDayPlan confirm(Long cycleId, DailyTaskConfirmRequest request, String user, boolean canSeeFinance, String workerEmail) {
        FarmingCycle cycle = cycleService.requireActive(cycleId);
        LocalDate day = request.date();
        checkDate(cycle, day, "Ngày làm việc");
        if (logRepository.existsByCycleIdAndTaskDateAndTaskKey(cycleId, day, request.taskKey())) {
            throw new ConflictException("Việc này đã được xác nhận.", "DAILY_TASK_ALREADY_DONE", null);
        }
        Planned task = compute(cycle, day, workerEmail).tasks().stream().filter(item -> item.key.equals(request.taskKey())).findFirst()
                .orElseThrow(() -> new BadRequestException("Việc không có trong phiếu việc ngày " + format(day) + ".", "DAILY_TASK_NOT_FOUND"));

        boolean measured = isMeasured(task.category);
        BigDecimal actual = !measured ? null : request.actualQuantity() != null ? request.actualQuantity().setScale(3, RoundingMode.HALF_UP) : task.total;
        if (measured && actual == null) {
            throw new BadRequestException("Chưa tính được lượng theo kế hoạch cho " + task.name + ". Hãy nhập lượng thực tế.", "DAILY_TASK_QUANTITY_REQUIRED");
        }
        String note = clean(request.note());
        boolean deviated = deviated(task, actual);
        if (deviated && note.isEmpty()) {
            throw new BadRequestException("Lượng thực tế lệch " + percent(task.total, actual) + " so với kế hoạch (" + amount(task.total) + " "
                    + task.unit.label() + "). Vui lòng ghi lý do.", "DAILY_TASK_NOTE_REQUIRED");
        }

        DailyTaskLog log = new DailyTaskLog();
        log.setCycle(cycle);
        log.setTaskDate(day);
        log.setTaskKey(task.key);
        log.setCategory(task.category);
        log.setTaskName(task.name);
        log.setMeal(task.meal);
        log.setPlannedQuantity(task.total);
        log.setActualQuantity(actual);
        log.setUsageUnit(task.unit);
        log.setDeviated(deviated);
        log.setNote(note);
        log.setDoneBy(user);
        log.setDoneAt(LocalDateTime.now(VN_ZONE));

        BigDecimal cost = BigDecimal.ZERO;
        if (measured && actual != null && actual.signum() > 0) {
            if (request.sourceItemId() != null) {
                task.lots = task.sources.stream().filter(lots -> lots.getFirst().getId().equals(request.sourceItemId())).findFirst()
                        .orElseThrow(() -> new BadRequestException("Kho nguồn không thuộc khu nuôi hoặc sai loại kho hoặc hàng hóa không phù hợp. Vui lòng tải lại phiếu việc.", "STOCK_SOURCE_INVALID"));
                task.item = task.lots.getFirst();
            }
            if (task.item == null) throw new BadRequestException(task.sources.size() > 1
                    ? "Có nhiều kho/hàng hóa phù hợp. Vui lòng chọn nguồn trước khi xác nhận."
                    : "Không tìm thấy hàng hóa có quy cách phù hợp trong kho cám/thuốc của khu nuôi.", "STOCK_SOURCE_REQUIRED");

            if (task.category == ProgramStepCategory.FEED) {
                BigDecimal kgPerBag = UsageMath.kgPerPack(task.item);
                if (kgPerBag == null || kgPerBag.signum() <= 0) {
                    throw new BadRequestException("Quy cách bao cám không hợp lệ.", "STOCK_UNIT_INVALID");
                }
                CycleOpenedFeed opened = openedFeedRepository
                        .findByCycleIdAndProductId(cycleId, task.item.getProduct().getId())
                        .orElse(null);
                BigDecimal prevKg = opened != null && opened.getRemainingKg() != null ? opened.getRemainingKg() : BigDecimal.ZERO;
                BigDecimal prevValue = opened != null && opened.getRemainingValue() != null ? opened.getRemainingValue() : BigDecimal.ZERO;
                BigDecimal shortfallKg = actual.subtract(prevKg).max(BigDecimal.ZERO);
                BigDecimal bagsToOpen = shortfallKg.signum() > 0
                        ? shortfallKg.divide(kgPerBag, 0, RoundingMode.CEILING).setScale(6)
                        : BigDecimal.ZERO.setScale(6);

                BigDecimal openedBagsCost = BigDecimal.ZERO;
                if (bagsToOpen.signum() > 0) {
                    if (sourceStock(task.lots).compareTo(bagsToOpen) < 0) {
                        throw new BadRequestException("Kho chỉ còn "
                                + amount(sourceStock(task.lots)) + " " + stockUnit(task.item) + ", cần xuất " + amount(bagsToOpen)
                                + " (nguyên bao). Hãy nhập kho trước khi xác nhận.", "STOCK_NOT_ENOUGH");
                    }
                    BigDecimal remaining = bagsToOpen;
                    for (InventoryItem item : task.lots) {
                        if (remaining.signum() <= 0) break;
                        entityManager.refresh(item);
                        BigDecimal take = item.getStock().min(remaining);
                        if (take.signum() <= 0) continue;
                        if (inventoryRepository.takeStock(item.getId(), take) != 1) {
                            throw new ConflictException("Tồn kho vừa thay đổi. Vui lòng tải lại và xác nhận lại.", "STOCK_CHANGED", null);
                        }
                        entityManager.refresh(item);
                        DailyStockAllocation allocation = new DailyStockAllocation();
                        allocation.setItem(item);
                        allocation.setQuantity(take);
                        log.getStockAllocations().add(allocation);
                        openedBagsCost = openedBagsCost.add(take.multiply(item.getPrice()));
                        remaining = remaining.subtract(take);
                    }
                    if (remaining.signum() > 0) {
                        throw new BadRequestException("Kho không đủ " + task.name + ", cần "
                                + amount(bagsToOpen) + " " + stockUnit(task.item) + ". Hãy nhập kho trước khi xác nhận.", "STOCK_NOT_ENOUGH");
                    }
                }

                BigDecimal openedBagsKg = bagsToOpen.multiply(kgPerBag).setScale(3, RoundingMode.HALF_UP);
                BigDecimal poolKg = prevKg.add(openedBagsKg).setScale(3, RoundingMode.HALF_UP);
                BigDecimal poolValue = prevValue.add(openedBagsCost).setScale(2, RoundingMode.HALF_UP);

                BigDecimal newRemainingKg;
                BigDecimal newRemainingValue;
                if (actual.compareTo(poolKg) >= 0) {
                    cost = poolValue.setScale(0, RoundingMode.HALF_UP);
                    newRemainingKg = BigDecimal.ZERO.setScale(3);
                    newRemainingValue = BigDecimal.ZERO.setScale(2);
                } else {
                    cost = poolValue.multiply(actual).divide(poolKg, 0, RoundingMode.HALF_UP);
                    newRemainingKg = poolKg.subtract(actual).setScale(3, RoundingMode.HALF_UP);
                    newRemainingValue = poolValue.subtract(cost).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
                }

                if (opened != null || newRemainingKg.signum() > 0) {
                    if (opened == null) {
                        opened = new CycleOpenedFeed();
                        opened.setCycle(cycle);
                        opened.setProduct(task.item.getProduct());
                    }
                    opened.setWarehouse(task.item.getWarehouse());
                    opened.setUnit(task.item.getUnit());
                    opened.setKgPerBag(kgPerBag);
                    opened.setRemainingKg(newRemainingKg);
                    opened.setRemainingValue(newRemainingValue);
                    opened.setUpdatedAt(LocalDateTime.now(VN_ZONE));
                    openedFeedRepository.saveAndFlush(opened);
                }

                log.setInventoryItem(task.item);
                log.setStockQuantity(bagsToOpen);
                log.setOpenedBagsKg(openedBagsKg);
                log.setOpenedBagsCost(openedBagsCost.setScale(2, RoundingMode.HALF_UP));
                BigDecimal bagUnitPrice = bagsToOpen.signum() > 0
                        ? openedBagsCost.divide(bagsToOpen, 2, RoundingMode.HALF_UP)
                        : cost.multiply(kgPerBag).divide(actual, 2, RoundingMode.HALF_UP);
                log.setUnitPrice(bagUnitPrice);
                log.setCost(cost);
            } else {
                BigDecimal packs = UsageMath.toStock(actual, task.unit, task.item, task.category == ProgramStepCategory.VACCINE);
                if (sourceStock(task.lots).compareTo(packs) < 0) throw new BadRequestException("Kho chỉ còn "
                        + amount(sourceStock(task.lots)) + " " + stockUnit(task.item) + ", cần " + amount(packs)
                        + ". Hãy nhập kho trước khi xác nhận.", "STOCK_NOT_ENOUGH");
                BigDecimal remaining = packs;
                for (InventoryItem item : task.lots) {
                    if (remaining.signum() <= 0) break;
                    entityManager.refresh(item);
                    BigDecimal take = item.getStock().min(remaining);
                    if (take.signum() <= 0) continue;
                    if (inventoryRepository.takeStock(item.getId(), take) != 1) {
                        throw new ConflictException("Tồn kho vừa thay đổi. Vui lòng tải lại và xác nhận lại.", "STOCK_CHANGED", null);
                    }
                    entityManager.refresh(item);
                    DailyStockAllocation allocation = new DailyStockAllocation();
                    allocation.setItem(item);
                    allocation.setQuantity(take);
                    log.getStockAllocations().add(allocation);
                    cost = cost.add(take.multiply(item.getPrice()));
                    remaining = remaining.subtract(take);
                }
                if (remaining.signum() > 0) throw new BadRequestException("Kho không đủ " + task.name + ", cần "
                        + amount(packs) + " " + stockUnit(task.item) + ". Hãy nhập kho trước khi xác nhận.", "STOCK_NOT_ENOUGH");
                cost = cost.setScale(0, RoundingMode.HALF_UP);
                log.setInventoryItem(task.item);
                log.setStockQuantity(packs);
                log.setUnitPrice(packs.signum() == 0 ? BigDecimal.ZERO : cost.divide(packs, 2, RoundingMode.HALF_UP));
                log.setCost(cost);
            }
        }
        String source = "Việc hôm nay" + (task.meal != null ? " · cữ " + task.meal + "/" + task.meals : "") + (note.isEmpty() ? "" : " · " + note);
        if (task.category == ProgramStepCategory.FEED && actual.signum() > 0) {
            FeedRecord record = new FeedRecord();
            record.setCycle(cycle);
            record.setRecordDate(day);
            record.setFeedName(task.item != null ? task.item.getProduct().getName() : task.name);
            record.setQuantityKg(actual);
            record.setUnitPrice(actual.signum() > 0 ? cost.divide(actual, 2, RoundingMode.HALF_UP) : BigDecimal.ZERO);
            record.setNote(source);
            record.setCreatedBy(user);
            log.setFeedRecord(feedRepository.save(record));
        } else if (cost.signum() > 0) {
            CycleExpense expense = new CycleExpense();
            expense.setCycle(cycle);
            expense.setExpenseDate(day);
            expense.setCategory(ExpenseCategory.MEDICINE);
            expense.setAmount(cost);
            expense.setNote(task.name + " · " + amount(actual) + " " + task.unit.label() + " · " + source);
            expense.setCreatedBy(user);
            log.setExpense(expenseRepository.save(expense));
        }
        logRepository.saveAndFlush(log);
        return response(cycle, day, compute(cycle, day, workerEmail), canSeeFinance, workerEmail);
    }

    /** Hoàn tác xác nhận nhầm: hoàn lại tồn kho, xóa nhật ký cám / khoản chi đã sinh ra. Công nhân chỉ hoàn tác việc của mình trong hôm nay. */
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.check') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public BarnDayPlan undo(Long cycleId, LocalDate date, String taskKey, String user, boolean owner, boolean canSeeFinance) {
        return undo(cycleId, date, taskKey, user, owner, canSeeFinance, null);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.check') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public BarnDayPlan undo(Long cycleId, LocalDate date, String taskKey, String user, boolean owner, boolean canSeeFinance, String workerEmail) {
        FarmingCycle cycle = cycleService.requireActive(cycleId);
        DailyTaskLog log = logRepository.findByCycleIdAndTaskDateAndTaskKey(cycleId, date, taskKey)
                .orElseThrow(() -> new ResourceNotFoundException("Việc này chưa được xác nhận."));
        if (!owner && (!log.getDoneBy().equalsIgnoreCase(user) || !date.equals(today()))) {
            throw new ConflictException("Công nhân chỉ hoàn tác được việc do mình xác nhận trong hôm nay.", "DAILY_TASK_UNDO_FORBIDDEN", null);
        }
        if (log.getCategory() == ProgramStepCategory.FEED && log.getOpenedBagsKg() != null && log.getInventoryItem() != null) {
            BigDecimal openedBagsKg = log.getOpenedBagsKg();
            BigDecimal openedBagsCost = log.getOpenedBagsCost() != null ? log.getOpenedBagsCost() : BigDecimal.ZERO;
            BigDecimal actualKg = log.getActualQuantity() != null ? log.getActualQuantity() : BigDecimal.ZERO;
            BigDecimal mealCost = log.getCost() != null ? log.getCost() : BigDecimal.ZERO;
            CycleOpenedFeed opened = openedFeedRepository
                    .findByCycleIdAndProductId(cycleId, log.getInventoryItem().getProduct().getId())
                    .orElse(null);
            BigDecimal currentKg = opened != null && opened.getRemainingKg() != null ? opened.getRemainingKg() : BigDecimal.ZERO;
            BigDecimal currentVal = opened != null && opened.getRemainingValue() != null ? opened.getRemainingValue() : BigDecimal.ZERO;
            BigDecimal restoredKg = currentKg.subtract(openedBagsKg).add(actualKg).setScale(3, RoundingMode.HALF_UP);
            if (restoredKg.signum() < 0) {
                throw new ConflictException(
                        "Cám mở bao từ cữ này đã được dùng ở cữ cho ăn sau. Hãy hoàn tác các cữ ăn sau trước khi hoàn tác cữ này.",
                        "OPENED_FEED_ALREADY_CONSUMED", null);
            }
            BigDecimal restoredVal = restoredKg.signum() == 0
                    ? BigDecimal.ZERO.setScale(2)
                    : currentVal.subtract(openedBagsCost).add(mealCost).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            if (opened != null || restoredKg.signum() > 0) {
                if (opened == null) {
                    opened = new CycleOpenedFeed();
                    opened.setCycle(cycle);
                    opened.setProduct(log.getInventoryItem().getProduct());
                    opened.setWarehouse(log.getInventoryItem().getWarehouse());
                    opened.setUnit(log.getInventoryItem().getUnit());
                    opened.setKgPerBag(UsageMath.kgPerPack(log.getInventoryItem()));
                }
                opened.setRemainingKg(restoredKg);
                opened.setRemainingValue(restoredVal);
                opened.setUpdatedAt(LocalDateTime.now(VN_ZONE));
                openedFeedRepository.saveAndFlush(opened);
            }
        }
        if (!log.getStockAllocations().isEmpty()) {
            for (DailyStockAllocation allocation : log.getStockAllocations()) {
                inventoryRepository.returnStock(allocation.getItem().getId(), allocation.getQuantity());
                entityManager.refresh(allocation.getItem());
            }
        } else if (log.getInventoryItem() != null && log.getStockQuantity() != null && log.getStockQuantity().signum() > 0) {
            inventoryRepository.returnStock(log.getInventoryItem().getId(), log.getStockQuantity());
            entityManager.refresh(log.getInventoryItem());
        }
        FeedRecord record = log.getFeedRecord();
        CycleExpense expense = log.getExpense();
        logRepository.delete(log);
        logRepository.flush();
        if (record != null) feedRepository.delete(record);
        if (expense != null) expenseRepository.delete(expense);
        return response(cycle, date, compute(cycle, date, workerEmail), canSeeFinance, workerEmail);
    }

    /** Xác nhận một công việc hằng ngày mặc định của chuồng (Thay trấu, Vệ sinh máng, Xịt rửa chuồng). */
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.check') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public BarnDayPlan checkRoutineTask(Long cycleId, RoutineTaskCheckRequest request, String user, boolean canSeeFinance, String workerEmail) {
        FarmingCycle cycle = cycleService.requireActive(cycleId);
        LocalDate day = request.date();
        checkDate(cycle, day, "Ngày làm việc");
        String code = request.taskCode().strip();
        if (!BarnRoutineTaskCatalog.isValid(code)) {
            throw new BadRequestException("Mã công việc mặc định không hợp lệ.", "ROUTINE_TASK_INVALID");
        }
        if (!BarnRoutineTaskCatalog.enabledCodes(cycle.getBarn()).contains(code)) {
            throw new BadRequestException("Công việc này đang tắt ở chuồng " + cycle.getBarn().getName() + ".", "ROUTINE_TASK_NOT_ENABLED");
        }
        if (routineCheckRepository.existsByCycleIdAndCheckDateAndTaskCode(cycleId, day, code)) {
            throw new ConflictException("Việc này đã được xác nhận.", "ROUTINE_TASK_ALREADY_DONE", null);
        }
        BarnRoutineTaskCheck check = new BarnRoutineTaskCheck();
        check.setCycle(cycle);
        check.setBarn(cycle.getBarn());
        check.setTaskCode(code);
        check.setTaskTitle(BarnRoutineTaskCatalog.titleOf(code));
        check.setCheckDate(day);
        check.setNote(clean(request.note()));
        check.setDoneBy(user);
        check.setDoneAt(LocalDateTime.now(VN_ZONE));
        routineCheckRepository.saveAndFlush(check);
        return response(cycle, day, compute(cycle, day, workerEmail), canSeeFinance, workerEmail);
    }

    /** Hoàn tác xác nhận việc hằng ngày mặc định của chuồng. Công nhân chỉ hoàn tác việc của mình trong hôm nay. */
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.check') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public BarnDayPlan uncheckRoutineTask(Long cycleId, LocalDate date, String taskCode, String user, boolean owner, boolean canSeeFinance, String workerEmail) {
        FarmingCycle cycle = cycleService.requireActive(cycleId);
        String code = taskCode == null ? "" : taskCode.strip();
        BarnRoutineTaskCheck check = routineCheckRepository.findByCycleIdAndCheckDateAndTaskCode(cycleId, date, code)
                .orElseThrow(() -> new ResourceNotFoundException("Việc này chưa được xác nhận."));
        if (!owner && (!check.getDoneBy().equalsIgnoreCase(user) || !date.equals(today()))) {
            throw new ConflictException("Công nhân chỉ hoàn tác được việc do mình xác nhận trong hôm nay.", "ROUTINE_TASK_UNDO_FORBIDDEN", null);
        }
        routineCheckRepository.delete(check);
        routineCheckRepository.flush();
        return response(cycle, date, compute(cycle, date, workerEmail), canSeeFinance, workerEmail);
    }

    // ---------------------------------------------------------------- plan

    private record FlockDay(Flock flock, int age, int heads) { }

    private record Plan(List<FlockDay> flocks, List<Planned> tasks, List<String> warnings) { }

    /** Một việc theo kế hoạch, gộp cho cả chuồng. shares: lượng của từng đàn; total null khi chưa tính được. */
    private static final class Planned {
        String key;
        String groupKey;
        ProgramStepCategory category;
        String name;
        Integer meal;
        Integer meals;
        AdministrationMethod method;
        UsageUnit unit;
        InventoryItem item;
        List<List<InventoryItem>> sources = List.of();
        List<InventoryItem> lots = List.of();
        /** Hàng hóa đã gắn nhưng chưa có quy cách đơn vị (không quy đổi được nên chưa trừ kho). */
        String itemWithoutContent;
        BigDecimal tempMin;
        BigDecimal tempMax;
        String note;
        BigDecimal total;
        /** Có đàn chưa tính được lượng (thiếu định mức, đơn vị liều chưa rõ, thuốc theo cám nhưng không có cám). */
        boolean unknown;
        final Set<BigDecimal> doses = new TreeSet<>();
        String doseUnit;
        /** Lượng của từng đàn, theo id đàn. */
        final Map<Long, BigDecimal> shares = new LinkedHashMap<>();
    }

    /**
     * Lấy lịch sử công việc các ngày qua cho Bảng tin với số lượng DB queries tối thiểu.
     * Nạp hàng loạt đàn, biến động, nhật ký việc và việc được giao bằng batch queries.
     */
    public List<DashboardResponse.DayTasks> taskHistory(LocalDate today, boolean canSeeFinance, String workerEmail, int historyDays) {
        LocalDate from = today.minusDays(historyDays - 1);
        LocalDate to = today.minusDays(1);
        PlanBatchContext ctx = loadPlanBatchContext(null, from, to, workerEmail, false, false);
        return buildTaskHistory(ctx, today, historyDays);
    }

    private List<DashboardResponse.DayTasks> buildTaskHistory(PlanBatchContext ctx, LocalDate today, int historyDays) {
        if (ctx.cycles().isEmpty()) {
            List<DashboardResponse.DayTasks> empty = new ArrayList<>();
            for (int back = historyDays - 1; back >= 1; back--) {
                empty.add(new DashboardResponse.DayTasks(today.minusDays(back), 0, 0, 0));
            }
            return empty;
        }
        List<DashboardResponse.DayTasks> days = new ArrayList<>();
        for (int back = historyDays - 1; back >= 1; back--) {
            LocalDate day = today.minusDays(back);
            int done = 0, total = 0;
            Map<Long, List<DailyTaskLog>> dayLogs = ctx.logsByDateAndCycle().getOrDefault(day, Map.of());
            Map<Long, List<WorkBoard.AssignedTask>> dayAssigned = ctx.assignedByDateAndBarn().getOrDefault(day, Map.of());
            for (FarmingCycle cycle : ctx.cycles()) {
                if (day.isBefore(cycle.getStartDate())) continue;
                List<Flock> flocks = ctx.flocksByCycle().getOrDefault(cycle.getId(), List.of());
                List<FlockMovement> movements = ctx.movementsByCycle().getOrDefault(cycle.getId(), List.of());
                Plan plan = computeWithPreloaded(cycle, day, flocks, movements, ctx.programsById());
                total += plan.tasks().size();
                List<DailyTaskLog> cycleLogs = dayLogs.getOrDefault(cycle.getId(), List.of());
                done += cycleLogs.size();
                Set<String> plannedKeys = new HashSet<>();
                for (Planned t : plan.tasks()) plannedKeys.add(t.key);
                for (DailyTaskLog l : cycleLogs) {
                    if (!plannedKeys.contains(l.getTaskKey())) total++;
                }
                List<WorkBoard.AssignedTask> assigned = dayAssigned.getOrDefault(cycle.getBarn().getId(), List.of());
                total += assigned.size();
                done += (int) assigned.stream().filter(t -> t.done() != null).count();
            }
            days.add(new DashboardResponse.DayTasks(day, done, total, total - done));
        }
        return days;
    }

    private Plan computeWithPreloaded(FarmingCycle cycle, LocalDate day,
                                      List<Flock> flocks, List<FlockMovement> movements,
                                      Map<Long, FarmingProgram> programsById) {
        return computeWithData(cycle, day, null, false, null, null, flocks, movements, programsById);
    }

    private Plan compute(FarmingCycle cycle, LocalDate day, String workerEmail) {
        return computeWithData(cycle, day, workerEmail, true, null, null, null, null, null);
    }

    private Plan computeWithData(FarmingCycle cycle, LocalDate day, String workerEmail, boolean resolveStock,
                               List<InventoryItem> preloadedInventory, Map<Long, Set<Long>> barnStoreIds,
                               List<Flock> preloadedFlocks, List<FlockMovement> preloadedMovements,
                               Map<Long, FarmingProgram> programsById) {
        List<Flock> flocks = preloadedFlocks != null ? preloadedFlocks : flockRepository.findAllByCycleIdOrderByImportDateAscIdAsc(cycle.getId());
        List<FlockMovement> movements = preloadedMovements != null ? preloadedMovements : movementRepository.findAllByFlock_Cycle_IdOrderByMovementDateAscIdAsc(cycle.getId());
        List<String> warnings = new ArrayList<>();
        List<FlockDay> present = new ArrayList<>();
        for (Flock flock : flocks) {
            if (flock.getImportDate().isAfter(day)) continue;
            int heads = headsAtEndOf(flock, day, movements);
            if (heads <= 0) continue;
            present.add(new FlockDay(flock, ageOn(flock, day), heads));
            if (flock.getProgram() == null) {
                warnings.add("Đàn " + flockCode(flock) + " chưa gắn chương trình nuôi nên chưa có việc.");
            }
        }

        Map<String, Planned> groups = new LinkedHashMap<>();
        for (FlockDay flockDay : present) {
            FarmingProgram rawProgram = flockDay.flock().getProgram();
            FarmingProgram program = rawProgram != null && programsById != null
                    ? programsById.getOrDefault(rawProgram.getId(), rawProgram)
                    : rawProgram;
            if (program == null) continue;
            // Công việc (WORK) không thuộc chương trình nuôi nữa; bỏ qua nếu còn sót trong dữ liệu cũ.
            List<FarmingProgramStep> steps = program.getSteps().stream()
                    .filter(step -> step.getCategory() != ProgramStepCategory.WORK)
                    .filter(step -> flockDay.age() >= step.getDayFrom() && flockDay.age() <= step.getDayTo()).toList();
            BigDecimal feedKg = steps.stream().filter(step -> step.getCategory() == ProgramStepCategory.FEED && step.getQuantity() != null)
                    .map(step -> grams(step.getQuantity(), flockDay.heads()).divide(BigDecimal.valueOf(1000), 3, RoundingMode.HALF_UP))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            for (FarmingProgramStep step : steps) {
                String groupKey = step.getCategory().name() + ":" + identity(step);
                Planned group = groups.computeIfAbsent(groupKey, key -> newGroup(key, step, cycle, workerEmail, resolveStock, preloadedInventory, barnStoreIds));
                if (step.getMealsPerDay() != null) group.meals = Math.max(group.meals == null ? 1 : group.meals, step.getMealsPerDay());
                if (step.getQuantity() != null) group.doses.add(step.getQuantity().stripTrailingZeros());
                BigDecimal share = share(step, flockDay, feedKg);
                if (share == null) group.unknown = true;
                group.shares.merge(flockDay.flock().getId(), share == null ? BigDecimal.ZERO : share, BigDecimal::add);
            }
        }

        List<Planned> tasks = new ArrayList<>();
        for (Planned group : groups.values()) {
            if (resolveStock) {
                boolean measured = isMeasured(group.category);
                if (measured && (group.unknown || group.unit == null)) {
                    group.unknown = true;
                    warnings.add(label(group.category) + " \"" + group.name + "\": chưa tính được lượng vì thiếu liều, đơn vị liều chưa rõ hoặc không có cám để trộn.");
                } else if (measured && group.item == null && group.itemWithoutContent != null) {
                    warnings.add("Hàng hóa " + group.itemWithoutContent + " chưa có quy cách đơn vị (ví dụ Bao 25kg = 25 kg) nên chưa trừ kho và chưa tính tiền.");
                } else if (measured && group.sources.size() > 1) {
                    warnings.add(label(group.category) + " \"" + group.name + "\": có nhiều nguồn phù hợp. Chọn kho nguồn khi xác nhận.");
                } else if (measured && group.item == null) {
                    warnings.add(label(group.category) + " \"" + group.name + "\" chưa xác định được hàng hóa có quy cách phù hợp trong kho cám/thuốc của khu nuôi nên chưa trừ kho và chưa tính tiền.");
                }
            }
            if (group.category == ProgramStepCategory.FEED) {
                int meals = group.meals == null ? 1 : group.meals;
                // Mỗi cữ = lượng cả ngày của chuồng / số cữ (không cộng các phần đã làm tròn của từng đàn).
                BigDecimal perMeal = group.unknown ? null : group.shares.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(meals), 3, RoundingMode.HALF_UP);
                for (int meal = 1; meal <= meals; meal++) {
                    Planned task = copy(group);
                    task.key = group.groupKey + ":M" + meal;
                    task.meal = meal;
                    task.meals = meals;
                    group.shares.forEach((flockId, value) -> task.shares.put(flockId, value.divide(BigDecimal.valueOf(meals), 3, RoundingMode.HALF_UP)));
                    task.total = perMeal;
                    tasks.add(task);
                }
            } else {
                Planned task = copy(group);
                task.key = group.groupKey;
                group.shares.forEach(task.shares::put);
                tasks.add(task);
            }
        }
        if (resolveStock) {
            for (Planned task : tasks) {
                boolean measured = isMeasured(task.category);
                if (task.category == ProgramStepCategory.FEED && task.unit != null) continue;
                task.total = !measured || task.unknown || task.unit == null ? null
                        : task.shares.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).setScale(3, RoundingMode.HALF_UP);
            }
            tasks.sort(Comparator.comparing((Planned task) -> ORDER.indexOf(task.category))
                    .thenComparing(task -> task.meal == null ? 0 : task.meal).thenComparing(task -> task.name));
        }
        return new Plan(present, tasks, warnings);
    }

    /** Số con của đàn cuối ngày: tồn hiện tại cộng lại những gì ra khỏi đàn sau ngày đó, trừ những gì vào sau ngày đó. */
    private static int headsAtEndOf(Flock flock, LocalDate day, List<FlockMovement> movements) {
        int heads = flock.getQuantity();
        for (FlockMovement movement : movements) {
            if (!movement.getFlock().getId().equals(flock.getId()) || !movement.getMovementDate().isAfter(day)) continue;
            switch (movement.getType()) {
                case IMPORT, TRANSFER_IN -> heads -= movement.getQuantity();
                case DEATH, CULL, HARVEST, TRANSFER_OUT -> heads += movement.getQuantity();
            }
        }
        return heads;
    }

    /** Lượng của một đàn cho một nội dung theo đơn vị hiển thị (kg cám, g / ml thuốc, liều vắc-xin); null nếu chưa tính được. */
    private static BigDecimal share(FarmingProgramStep step, FlockDay flockDay, BigDecimal feedKg) {
        if (step.getQuantity() == null) return null;
        switch (step.getCategory()) {
            case FEED:
                
                return grams(step.getQuantity(), flockDay.heads()).divide(BigDecimal.valueOf(1000), 3, RoundingMode.HALF_UP);

            case MEDICINE, DRINKING_MEDICINE, VACCINE: {
                UsageMath.Basis basis = UsageMath.basis(step.getCategory(), step.getUnit());
                if (basis == null || UsageMath.usageUnit(step.getCategory(), step.getUnit()) == null) return null;
                BigDecimal base = switch (basis) {
                    case PER_HEAD -> BigDecimal.valueOf(flockDay.heads());
                    case PER_1000_HEADS -> BigDecimal.valueOf(flockDay.heads()).divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
                    case PER_FEED_KG -> feedKg;
                    case PER_WATER_LITER -> feedKg.multiply(UsageMath.WATER_LITERS_PER_FEED_KG);
                };
                if (base.signum() == 0 && basis != UsageMath.Basis.PER_HEAD && basis != UsageMath.Basis.PER_1000_HEADS) return null;
                return step.getQuantity().multiply(base).setScale(3, RoundingMode.HALF_UP);
            }
            default:
                return BigDecimal.ZERO;
        }
    }

    private static BigDecimal grams(BigDecimal perHead, int heads) { return perHead.multiply(BigDecimal.valueOf(heads)); }

    /** Việc cùng hàng hóa (hoặc cùng tên khi chưa gắn hàng hóa) của các đàn được gộp làm một. */
    private static String identity(FarmingProgramStep step) {
        if (step.getInventoryItem() != null
                && step.getCategory() != ProgramStepCategory.TEMPERATURE
                && step.getCategory() != ProgramStepCategory.WORK
                && step.getCategory() != ProgramStepCategory.CARE_PROCEDURE) {
            return "I" + step.getInventoryItem().getId();
        }
        String name = step.getName().strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        return "N" + (name.length() > 90 ? name.substring(0, 90) : name);
    }

    private Planned newGroup(String key, FarmingProgramStep step, FarmingCycle cycle, String workerEmail,
                             boolean resolveStock, List<InventoryItem> preloadedInventory, Map<Long, Set<Long>> barnStoreIds) {
        Planned group = new Planned();
        group.groupKey = key;
        group.category = step.getCategory();
        group.name = step.getInventoryItem() != null ? step.getInventoryItem().getProduct().getName() : step.getName();
        group.method = step.getMethod();
        group.unit = UsageMath.displayUnit(step.getCategory(), step.getUnit());
        if (resolveStock) {
            group.sources = stockSources.resolve(cycle, step, workerEmail, preloadedInventory, barnStoreIds);
            if (group.sources.size() == 1) {
                group.lots = group.sources.getFirst();
                group.item = group.lots.getFirst();
            }
            if (step.getInventoryItem() != null && !UsageMath.hasContent(step.getInventoryItem())) {
                group.itemWithoutContent = step.getInventoryItem().getProduct().getName();
            }
        }
        group.tempMin = step.getTempMin();
        group.tempMax = step.getTempMax();
        group.note = step.getNote();
        group.doseUnit = step.getUnit();
        if (step.getInventoryItem() != null && !step.getName().equalsIgnoreCase(group.name)) {
            group.note = (step.getName() + (step.getNote() == null || step.getNote().isBlank() ? "" : " · " + step.getNote()));
        }
        return group;
    }

    private static Planned copy(Planned group) {
        Planned task = new Planned();
        task.groupKey = group.groupKey;
        task.category = group.category;
        task.name = group.name;
        task.meals = group.meals;
        task.method = group.method;
        task.unit = group.unit;
        task.item = group.item;
        task.sources = group.sources;
        task.lots = group.lots;
        task.unknown = group.unknown;
        task.tempMin = group.tempMin;
        task.tempMax = group.tempMax;
        task.note = group.note;
        task.doses.addAll(group.doses);
        task.doseUnit = group.doseUnit;
        return task;
    }

    private static boolean deviated(Planned task, BigDecimal actual) {
        if (task.total == null || actual == null) return false;
        if (task.total.signum() == 0) return actual.signum() != 0;
        BigDecimal limit = task.category == ProgramStepCategory.FEED ? FEED_TOLERANCE : DOSE_TOLERANCE;
        BigDecimal ratio = actual.subtract(task.total).abs().divide(task.total, 4, RoundingMode.HALF_UP);
        return ratio.compareTo(limit) > 0;
    }

    // ---------------------------------------------------------------- response

    private BarnDayPlan response(FarmingCycle cycle, LocalDate day, Plan plan, boolean canSeeFinance, String workerEmail) {
        List<CycleOpenedFeed> openedFeeds = day.equals(today()) || cycle.getStatus() == CycleStatus.ACTIVE
                ? openedFeedRepository.findAllByCycleIdAndRemainingKgGreaterThanOrderByIdAsc(cycle.getId(), BigDecimal.ZERO)
                : List.of();
        List<DailyTaskLog> allLogs = logRepository.findAllByCycleIdAndTaskDate(cycle.getId(), day);
        List<BarnRoutineTaskCheck> routineChecks = routineCheckRepository.findAllByCycleIdAndCheckDate(cycle.getId(), day);
        List<String> doneEmails = new ArrayList<>();
        for (DailyTaskLog log : allLogs) {
            if (log.getDoneBy() != null) doneEmails.add(log.getDoneBy());
        }
        for (BarnRoutineTaskCheck rc : routineChecks) {
            if (rc.getDoneBy() != null) doneEmails.add(rc.getDoneBy());
        }
        return responseWithData(
                cycle, day, plan, canSeeFinance, true, null, null,
                allLogs,
                workAssignment.workersOf(cycle.getBarn().getId()),
                workAssignment.tasksOf(cycle.getBarn().getId(), day, workerEmail),
                openedFeeds,
                routineChecks,
                farmService.firstMealTime(),
                workAssignment.namesByEmail(doneEmails));
    }

    private BarnDayPlan responseWithData(
            FarmingCycle cycle, LocalDate day, Plan plan, boolean canSeeFinance,
            boolean resolveStock, Map<String, BigDecimal> sharedAverages,
            List<InventoryItem> preloadedInventory,
            List<DailyTaskLog> allLogs,
            List<WorkBoard.WorkerRef> workers,
            List<WorkBoard.AssignedTask> assignedTasks,
            List<CycleOpenedFeed> openedFeeds,
            List<BarnRoutineTaskCheck> routineChecks,
            LocalTime firstMeal,
            Map<String, String> namesByEmail) {
        Barn barn = cycle.getBarn();
        Map<Long, FlockDay> flocks = new LinkedHashMap<>();
        for (FlockDay flockDay : plan.flocks()) flocks.put(flockDay.flock().getId(), flockDay);
        Map<String, DailyTaskLog> logs = new LinkedHashMap<>();
        for (DailyTaskLog log : allLogs) logs.put(log.getTaskKey(), log);

        List<OpenedFeedBalance> openedFeedBalances = CycleService.toOpenedBalances(openedFeeds, canSeeFinance);
        Map<Long, BigDecimal> remainingOpenedByProduct = new HashMap<>();
        if (openedFeeds != null) {
            for (CycleOpenedFeed f : openedFeeds) {
                if (f.getProduct() != null && f.getRemainingKg() != null && f.getRemainingKg().signum() > 0) {
                    remainingOpenedByProduct.merge(f.getProduct().getId(), f.getRemainingKg(), BigDecimal::add);
                }
            }
        }

        List<String> warnings = new ArrayList<>(plan.warnings());
        Map<Long, BigDecimal> remainingByItem = new LinkedHashMap<>();
        Map<Long, InventoryItem> items = new LinkedHashMap<>();
        Map<Long, BigDecimal> available = new LinkedHashMap<>();
        Map<String, BigDecimal> averages = sharedAverages != null ? sharedAverages : new HashMap<>();
        BigDecimal plannedTotal = BigDecimal.ZERO;
        List<BarnDayPlan.Task> tasks = new ArrayList<>();
        for (Planned task : plan.tasks()) {
            DailyTaskLog log = logs.remove(task.key);
            BigDecimal stock = null;
            BigDecimal requiredStockForToday = null;
            BigDecimal pricedStock = null;
            BigDecimal averagePrice = null;
            BigDecimal plannedCost = null;
            BigDecimal openedFeedKg = null;
            Integer bagsToOpen = null;
            if (resolveStock) {
                if (task.category == ProgramStepCategory.FEED && task.item != null && task.total != null) {
                    BigDecimal kgPerBag = UsageMath.kgPerPack(task.item);
                    Long productId = task.item.getProduct().getId();
                    BigDecimal availableOpened = remainingOpenedByProduct.getOrDefault(productId, BigDecimal.ZERO);
                    openedFeedKg = availableOpened.setScale(3, RoundingMode.HALF_UP);
                    stock = UsageMath.toStock(task.total, task.unit, task.item, false);
                    if (log == null) {
                        BigDecimal shortfall = task.total.subtract(availableOpened).max(BigDecimal.ZERO);
                        int bagsInt = (shortfall.signum() > 0 && kgPerBag != null && kgPerBag.signum() > 0)
                                ? shortfall.divide(kgPerBag, 0, RoundingMode.CEILING).intValue()
                                : 0;
                        bagsToOpen = bagsInt;
                        requiredStockForToday = BigDecimal.valueOf(bagsInt).setScale(6);
                        if (kgPerBag != null && kgPerBag.signum() > 0) {
                            BigDecimal nextOpened = availableOpened
                                    .add(requiredStockForToday.multiply(kgPerBag))
                                    .subtract(task.total)
                                    .max(BigDecimal.ZERO);
                            remainingOpenedByProduct.put(productId, nextOpened);
                        }
                    } else {
                        bagsToOpen = log.getStockQuantity() != null ? log.getStockQuantity().intValue() : 0;
                        requiredStockForToday = log.getStockQuantity();
                    }
                    pricedStock = stock;
                    averagePrice = canSeeFinance ? averagePrice(task.item, averages, preloadedInventory) : null;
                } else {
                    stock = task.item != null && task.total != null
                            ? UsageMath.toStock(task.total, task.unit, task.item, task.category == ProgramStepCategory.VACCINE) : null;
                    requiredStockForToday = stock;
                    // Hoạch định chi phí theo giá trung bình các kho; chưa chọn được kho nguồn thì lấy quy cách của nguồn đầu tiên.
                    InventoryItem priced = task.item != null ? task.item : task.sources.isEmpty() ? null : task.sources.getFirst().getFirst();
                    pricedStock = stock != null ? stock : priced != null && task.total != null
                            ? UsageMath.toStock(task.total, task.unit, priced, task.category == ProgramStepCategory.VACCINE) : null;
                    averagePrice = canSeeFinance && priced != null ? averagePrice(priced, averages, preloadedInventory) : null;
                }
                plannedCost = averagePrice != null && pricedStock != null
                        ? pricedStock.multiply(averagePrice).setScale(0, RoundingMode.HALF_UP) : null;
                if (plannedCost != null) plannedTotal = plannedTotal.add(plannedCost);
                if (log == null && requiredStockForToday != null && task.item != null && requiredStockForToday.signum() > 0) {
                    remainingByItem.merge(task.item.getId(), requiredStockForToday, BigDecimal::add);
                    items.put(task.item.getId(), task.item);
                    available.put(task.item.getId(), sourceStock(task.lots));
                }
            }
            String time = task.category == ProgramStepCategory.FEED && task.meal != null && task.meals != null
                    ? FarmService.mealTime(firstMeal, task.meal, task.meals).toString() : null;
            tasks.add(new BarnDayPlan.Task(task.key, task.category, task.name, task.meal, task.meals, time, task.method, doseText(task),
                    task.total, task.unit == null ? null : task.unit.label(), stock, task.item == null ? null : stockUnit(task.item),
                    task.item == null ? null : task.item.getId(), task.item == null ? null : task.item.getProduct().getName(),
                    task.item == null ? null : sourceStock(task.lots),
                    task.item == null || requiredStockForToday == null || log != null ? null : sourceStock(task.lots).compareTo(requiredStockForToday) >= 0,
                    task.tempMin, task.tempMax, task.note,
                    task.shares.entrySet().stream().map(entry -> {
                        FlockDay flockDay = flocks.get(entry.getKey());
                        return new BarnDayPlan.Share(entry.getKey(), flockCode(flockDay.flock()), flockDay.age(), flockDay.heads(),
                                task.unknown ? null : entry.getValue());
                    }).toList(),
                    log == null ? null : done(log, canSeeFinance, namesByEmail),
                    task.sources.stream().map(lots -> new BarnDayPlan.StockSource(lots.getFirst().getId(),
                            lots.getFirst().getWarehouse().getName(), stockUnit(lots.getFirst()), sourceStock(lots))).toList(),
                    averagePrice, plannedCost, openedFeedKg, bagsToOpen));
        }
        // Việc đã xác nhận nhưng không còn trong kế hoạch (đổi chương trình, đàn đã bán hết...) vẫn hiện để xem và hoàn tác.
        for (DailyTaskLog log : logs.values()) {
            tasks.add(new BarnDayPlan.Task(log.getTaskKey(), log.getCategory(), log.getTaskName(), log.getMeal(), null, null, null, null,
                    log.getPlannedQuantity(), log.getUsageUnit() == null ? null : log.getUsageUnit().label(), null,
                    log.getInventoryItem() == null ? null : stockUnit(log.getInventoryItem()),
                    log.getInventoryItem() == null ? null : log.getInventoryItem().getId(),
                    log.getInventoryItem() == null ? null : log.getInventoryItem().getProduct().getName(), null, null, null, null,
                    "Không còn trong kế hoạch hiện tại.", List.of(), done(log, canSeeFinance, namesByEmail), List.of(), null, null, null, null));
        }
        if (resolveStock) {
            remainingByItem.forEach((id, need) -> {
                InventoryItem item = items.get(id);
                if (available.get(id).compareTo(need) < 0) {
                    warnings.add("Kho chỉ còn " + amount(available.get(id)) + " " + stockUnit(item) + " " + item.getProduct().getName()
                            + ", các việc còn lại trong ngày cần " + amount(need) + ".");
                }
            });
        }

        List<DailyTaskLog> all = allLogs;
        BigDecimal cost = canSeeFinance ? all.stream().map(DailyTaskLog::getCost).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(0, RoundingMode.HALF_UP) : null;
        Map<String, BarnRoutineTaskCheck> checksByCode = new LinkedHashMap<>();
        if (routineChecks != null) {
            for (BarnRoutineTaskCheck rc : routineChecks) {
                checksByCode.put(rc.getTaskCode(), rc);
            }
        }
        List<BarnDayPlan.RoutineTask> routineTasks = new ArrayList<>();
        Set<String> seenRoutineCodes = new HashSet<>();
        for (String code : BarnRoutineTaskCatalog.enabledCodes(barn)) {
            seenRoutineCodes.add(code);
            BarnRoutineTaskCheck rc = checksByCode.get(code);
            BarnDayPlan.RoutineDone done = rc == null ? null
                    : new BarnDayPlan.RoutineDone(rc.getId(), rc.getDoneBy(), WorkAssignmentService.resolveName(rc.getDoneBy(), namesByEmail), rc.getDoneAt(), rc.getNote());
            routineTasks.add(new BarnDayPlan.RoutineTask(code, BarnRoutineTaskCatalog.titleOf(code), done));
        }
        for (BarnRoutineTaskCheck rc : checksByCode.values()) {
            if (!seenRoutineCodes.contains(rc.getTaskCode())) {
                routineTasks.add(new BarnDayPlan.RoutineTask(
                        rc.getTaskCode(),
                        rc.getTaskTitle(),
                        new BarnDayPlan.RoutineDone(rc.getId(), rc.getDoneBy(), WorkAssignmentService.resolveName(rc.getDoneBy(), namesByEmail), rc.getDoneAt(), rc.getNote())));
            }
        }
        return new BarnDayPlan(cycle.getId(), cycleCode(cycle), barn.getId(), barn.getName(), barn.getArea().getName(), day,
                plan.flocks().stream().mapToInt(FlockDay::heads).sum(),
                plan.flocks().stream().map(f -> new BarnDayPlan.FlockLine(f.flock().getId(), flockCode(f.flock()), f.flock().getName(),
                        f.flock().getProgram() == null ? null : f.flock().getProgram().getName(), f.age(), f.heads())).toList(),
                tasks, all.size(), cost, canSeeFinance ? plannedTotal : null, warnings, workers, assignedTasks, openedFeedBalances, routineTasks);
    }

    /** Giá trung bình một đơn vị tồn của mặt hàng (cùng quy cách) trong kho nguồn: bình quân theo tồn, hết tồn thì trung bình giá. */
    private BigDecimal averagePrice(InventoryItem item, Map<String, BigDecimal> cache, List<InventoryItem> preloadedInventory) {
        Long unitId = item.getUnit() == null ? null : item.getUnit().getId();
        return cache.computeIfAbsent(item.getWarehouse().getId() + ":" + item.getProduct().getId() + ":" + unitId, ignored -> {
            List<InventoryItem> candidates = preloadedInventory != null
                    ? preloadedInventory.stream().filter(other -> other.getProduct().getId().equals(item.getProduct().getId())).toList()
                    : inventoryRepository.findByProduct_Id(item.getProduct().getId());
            List<InventoryItem> same = candidates.stream()
                    .filter(other -> other.getWarehouse().getId().equals(item.getWarehouse().getId()))
                    .filter(other -> Objects.equals(other.getUnit() == null ? null : other.getUnit().getId(), unitId)).toList();
            List<InventoryItem> inStock = same.stream().filter(other -> other.getStock().signum() > 0).toList();
            BigDecimal stock = inStock.stream().map(InventoryItem::getStock).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (stock.signum() > 0) {
                return inStock.stream().map(other -> other.getPrice().multiply(other.getStock())).reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(stock, 2, RoundingMode.HALF_UP);
            }
            if (same.isEmpty()) return item.getPrice();
            return same.stream().map(InventoryItem::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(same.size()), 2, RoundingMode.HALF_UP);
        });
    }

    private static BarnDayPlan.Done done(DailyTaskLog log, boolean canSeeFinance, Map<String, String> namesByEmail) {
        return new BarnDayPlan.Done(log.getId(), log.getActualQuantity(), log.getStockQuantity(),
                canSeeFinance ? log.getUnitPrice() : null, canSeeFinance ? log.getCost() : null, log.isDeviated(), log.getNote(),
                log.getDoneBy(), WorkAssignmentService.resolveName(log.getDoneBy(), namesByEmail), log.getDoneAt());
    }

    /** Định mức cho 1 con hiển thị trên phiếu, ví dụ "85 g/con/ngày" hoặc "80–85 g/con/ngày" khi các đàn khác mức. */
    private static String doseText(Planned task) {
        if (task.doses.isEmpty() || task.doseUnit == null || task.doseUnit.isBlank()) return null;
        List<BigDecimal> doses = new ArrayList<>(task.doses);
        String low = amount(doses.get(0)), high = amount(doses.get(doses.size() - 1));
        return (low.equals(high) ? low : low + "–" + high) + " " + task.doseUnit;
    }

    private static BigDecimal sourceStock(List<InventoryItem> lots) {
        return lots.stream().map(InventoryItem::getStock).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String stockUnit(InventoryItem item) {
        return item.getUnit() == null ? "" : item.getUnit().getName();
    }

    private static String label(ProgramStepCategory category) {
        return switch (category) {
            case FEED -> "Cám";
            case MEDICINE -> "Thuốc trộn";
            case DRINKING_MEDICINE -> "Lịch uống thuốc";
            case VACCINE -> "Vắc-xin";
            case CARE_PROCEDURE -> "Thủ thuật";
            case TEMPERATURE -> "Nhiệt độ";
            case WORK -> "Công việc";
        };
    }

    private static String percent(BigDecimal planned, BigDecimal actual) {
        if (planned == null || planned.signum() == 0) return "so với 0";
        BigDecimal pct = actual.subtract(planned).multiply(BigDecimal.valueOf(100)).divide(planned, 1, RoundingMode.HALF_UP);
        return (pct.signum() > 0 ? "+" : "") + pct.stripTrailingZeros().toPlainString().replace('.', ',') + "%";
    }

    /** Số kiểu Việt Nam: 1.650,7 */
    static String amount(BigDecimal value) {
        if (value == null) return "";
        java.text.DecimalFormat format = new java.text.DecimalFormat("#,##0.###", java.text.DecimalFormatSymbols.getInstance(Locale.forLanguageTag("vi-VN")));
        return format.format(value);
    }
}
