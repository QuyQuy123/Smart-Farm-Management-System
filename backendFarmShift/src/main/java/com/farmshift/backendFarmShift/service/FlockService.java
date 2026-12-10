package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.dto.request.FlockHarvestRequest;
import com.farmshift.backendFarmShift.dto.request.FlockImportRequest;
import com.farmshift.backendFarmShift.dto.request.FlockLossRequest;
import com.farmshift.backendFarmShift.dto.request.FlockProgramRequest;
import com.farmshift.backendFarmShift.dto.request.FlockTransferRequest;
import com.farmshift.backendFarmShift.dto.response.FlockMovementResponse;
import com.farmshift.backendFarmShift.dto.response.FlockResponse;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import com.farmshift.backendFarmShift.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static com.farmshift.backendFarmShift.service.CycleService.*;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FlockService {
    private static final BigDecimal CRITICAL_LOSS_RATE_PERCENT = new BigDecimal("0.5");

    private final FlockRepository repository;
    private final FlockMovementRepository movementRepository;
    private final FarmingCycleRepository cycleRepository;
    private final WeightSampleRepository weightRepository;
    private final CycleService cycleService;
    private final BarnService barnService;
    private final FarmingProgramService programService;
    private final SupplierRepository supplierRepository;
    private final PurchaseService purchaseService;
    private final WebPushService webPushService;
    private final FeedRecordRepository feedRecords;
    private final DailyTaskLogRepository dailyTasks;
    private final CycleDiseaseRepository diseases;
    private final SalesOrderRepository salesOrders;

    @Autowired(required = false)
    private BarnRepository barnRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired(required = false)
    private java.time.Clock importClock = java.time.Clock.system(VN_ZONE);

    /** Nhập đàn con giống vào lứa đang nuôi. */
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'cycle.manage') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public FlockResponse importFlock(Long cycleId, FlockImportRequest request, String user) {
        FarmingCycle cycle = cycleService.requireActive(cycleId);
        Barn barn = lockBarn(cycle.getBarn());
        entityManager.refresh(cycle);
        cycleService.requireActive(cycleId);
        LocalDate date = request.importDate();
        checkDate(cycle, date, "Ngày nhập đàn");
        List<Flock> existing = repository.findAllByCycleIdOrderByImportDateAscIdAsc(cycleId);
        checkImportWindow(cycle, date, existing, true);
        checkComposition(existing, request.gender());
        checkAgeSpread(existing, date, request.ageAtImport());
        checkCapacity(barn, request.quantity());
        Supplier supplier = request.supplierId() == null ? null : supplierRepository.findById(request.supplierId())
                .orElseThrow(() -> new ResourceNotFoundException("Nhà cung cấp đã chọn không tồn tại."));

        Flock flock = new Flock();
        flock.setCycle(cycle);
        flock.setName(FarmAreaService.normalizeName(request.name()));
        flock.setImportDate(date);
        flock.setAgeAtImport(request.ageAtImport());
        if (request.programId() != null) {
            flock.setProgram(programService.find(request.programId()));
        } else {
            FarmingProgram existingProgram = repository.findAllByCycleIdOrderByImportDateAscIdAsc(cycleId).stream()
                    .filter(f -> f.getStatus() == FlockStatus.ACTIVE && f.getProgram() != null)
                    .map(Flock::getProgram)
                    .findFirst()
                    .orElse(null);
            if (existingProgram != null && ageOn(flock, today()) <= existingProgram.getDurationDays()) {
                flock.setProgram(existingProgram);
            }
        }
        flock.setGender(request.gender());
        flock.setSourceType(FlockSource.PURCHASE);
        flock.setSupplier(supplier);
        // source_note giữ tên nguồn nhập dạng chữ cho dữ liệu cũ / báo cáo; có nhà cung cấp thì lấy tên nhà cung cấp.
        flock.setSourceNote(supplier != null ? supplier.getName()
                : request.sourceNote() == null || request.sourceNote().isBlank() ? "Khác" : request.sourceNote().strip());
        flock.setImportQuantity(request.quantity());
        flock.setImportAvgWeight(request.avgWeight());
        flock.setUnitPrice(request.unitPrice());
        flock.setQuantity(request.quantity());
        flock.setStatus(FlockStatus.ACTIVE);
        flock.setNote(clean(request.note()));
        repository.save(flock);
        record(flock, FlockMovementType.IMPORT, date, request.quantity(), weightOf(request.avgWeight(), request.quantity()), null, null, flock.getNote(), user);
        barn.setCurrentQuantity(barn.getCurrentQuantity() + request.quantity());
        // Mua ngoài có nhà cung cấp và có tiền thì ghi luôn hóa đơn nhập hàng (công nợ nhà cung cấp, chi phí con giống).
        PurchaseInvoice invoice = supplier != null && request.unitPrice().signum() > 0
                ? purchaseService.createForFlock(flock, supplier, request.paymentStatus()) : null;
        return flockResponse(flock, today(), true, invoice);
    }

    /** Correct the initial declaration before a breeding program or downstream activity. */
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'cycle.manage') and @permissionScope.flock(@rolePermissions.currentAuthentication(), #flockId)")
    public FlockResponse updateImport(Long flockId, FlockImportRequest request, String user) {
        Flock flock = correctionTarget(flockId);
        FarmingCycle cycle = flock.getCycle();
        if (request.programId() != null) throw correctionLocked("Vui lòng lưu thông tin đàn trước, sau đó gắn chương trình nuôi riêng.");
        List<Flock> others = repository.findAllByCycleIdOrderByImportDateAscIdAsc(cycle.getId()).stream()
                .filter(other -> !other.getId().equals(flockId)).toList();
        checkDate(cycle, request.importDate(), "Ngày nhập đàn");
        checkImportWindow(cycle, request.importDate(), others, false);
        checkComposition(others, request.gender());
        checkAgeSpread(others, request.importDate(), request.ageAtImport());
        Barn barn = cycle.getBarn();
        int difference = request.quantity() - flock.getImportQuantity();
        if (difference > 0) checkCapacity(barn, difference);
        if ((long) barn.getCurrentQuantity() + difference < 0) throw correctionLocked("Số dư đàn và chuồng không khớp. Vui lòng kiểm tra lại nhật ký.");
        Supplier supplier = request.supplierId() == null ? null : supplierRepository.findById(request.supplierId())
                .orElseThrow(() -> new ResourceNotFoundException("Nhà cung cấp đã chọn không tồn tại."));
        flock.setName(FarmAreaService.normalizeName(request.name()));
        flock.setGender(request.gender());
        flock.setImportDate(request.importDate());
        flock.setAgeAtImport(request.ageAtImport());
        flock.setImportQuantity(request.quantity());
        flock.setQuantity(request.quantity());
        flock.setImportAvgWeight(request.avgWeight());
        flock.setUnitPrice(request.unitPrice());
        flock.setSupplier(supplier);
        flock.setSourceNote(supplier != null ? supplier.getName() : request.sourceNote() == null || request.sourceNote().isBlank() ? "Khác" : request.sourceNote().strip());
        flock.setNote(clean(request.note()));
        barn.setCurrentQuantity(barn.getCurrentQuantity() + difference);
        List<FlockMovement> initial = movementRepository.findAllByFlock_Cycle_IdOrderByMovementDateAscIdAsc(cycle.getId()).stream()
                .filter(m -> m.getFlock().getId().equals(flockId)).toList();
        if (initial.isEmpty()) {
            record(flock, FlockMovementType.IMPORT, request.importDate(), request.quantity(), weightOf(request.avgWeight(), request.quantity()), null, null, flock.getNote(), user);
        } else {
            FlockMovement imported = initial.get(0);
            imported.setMovementDate(request.importDate()); imported.setQuantity(request.quantity());
            imported.setWeightKg(weightOf(request.avgWeight(), request.quantity())); imported.setNote(flock.getNote());
        }
        repository.saveAndFlush(flock);
        PurchaseInvoice invoice = purchaseService.syncCorrectedFlock(flock, supplier, request.paymentStatus());
        return flockResponse(flock, today(), true, invoice);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'cycle.manage') and @permissionScope.flock(@rolePermissions.currentAuthentication(), #flockId)")
    public void deleteImport(Long flockId) {
        Flock flock = correctionTarget(flockId);
        Barn barn = flock.getCycle().getBarn();
        if (barn.getCurrentQuantity() < flock.getQuantity()) throw correctionLocked("Số dư đàn và chuồng không khớp. Vui lòng kiểm tra lại nhật ký.");
        purchaseService.deleteCorrectableFlockInvoices(flockId);
        List<FlockMovement> initial = movementRepository.findAllByFlock_Cycle_IdOrderByMovementDateAscIdAsc(flock.getCycle().getId()).stream()
                .filter(m -> m.getFlock().getId().equals(flockId)).toList();
        movementRepository.deleteAll(initial); movementRepository.flush();
        barn.setCurrentQuantity(barn.getCurrentQuantity() - flock.getQuantity());
        repository.delete(flock); repository.flush();
    }

    private Flock correctionTarget(Long id) {
        Flock original = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đàn."));
        lockBarn(original.getCycle().getBarn());
        FarmingCycle cycle = original.getCycle();
        entityManager.refresh(cycle);
        if (cycle.getStatus() != CycleStatus.ACTIVE) throw correctionLocked("Lứa nuôi đã kết thúc nên không thể sửa hoặc xóa đàn.");
        List<Flock> all = repository.findAllByCycleIdForUpdate(cycle.getId());
        all.forEach(entityManager::refresh);
        Flock flock = all.stream().filter(f -> f.getId().equals(id)).findFirst().orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đàn."));
        if (all.stream().anyMatch(f -> f.getProgram() != null)) throw correctionLocked("Lứa đã có chương trình nuôi. Không thể sửa hoặc xóa thông tin nhập đàn.");
        if (flock.getSourceType() != FlockSource.PURCHASE || flock.getStatus() != FlockStatus.ACTIVE || flock.getQuantity() != flock.getImportQuantity()) {
            throw correctionLocked("Chỉ được sửa hoặc xóa đàn nhập mua còn nguyên số con ban đầu, chưa phát sinh chăn nuôi.");
        }
        List<FlockMovement> history = movementRepository.findAllByFlock_Cycle_IdOrderByMovementDateAscIdAsc(cycle.getId());
        long imports = history.stream().filter(m -> m.getFlock().getId().equals(id) && m.getType() == FlockMovementType.IMPORT).count();
        if (imports > 1 || history.stream().anyMatch(m -> (m.getFlock().getId().equals(id) && m.getType() != FlockMovementType.IMPORT)
                || (m.getRelatedFlock() != null && m.getRelatedFlock().getId().equals(id)))
                || repository.existsBySourceFlock_Id(id) || feedRecords.existsByCycleId(cycle.getId())
                || weightRepository.existsByCycleId(cycle.getId()) || dailyTasks.existsByCycleId(cycle.getId())
                || diseases.existsByCycleId(cycle.getId()) || salesOrders.existsByCycle_IdOrFlockId(cycle.getId(), id)) {
            throw correctionLocked("Lứa đã có nhật ký, biến động đàn hoặc chứng từ liên quan. Không thể sửa hoặc xóa khai báo nhập đàn.");
        }
        purchaseService.requireCorrectableFlockInvoices(id);
        return flock;
    }

    private static BadRequestException correctionLocked(String message) { return new BadRequestException(message, "FLOCK_CORRECTION_LOCKED"); }

    private static void checkComposition(List<Flock> existing, FlockGender gender) {
        java.util.Set<FlockGender> seen = java.util.EnumSet.noneOf(FlockGender.class);
        boolean duplicate = existing.stream().anyMatch(f -> f.getGender() == null || !seen.add(f.getGender()));
        if (duplicate || (seen.contains(FlockGender.MIXED) && existing.size() > 1)) {
            throw new BadRequestException("Lứa đang có các đàn trùng giới tính hoặc trộn Xô với Trống/Mái. Vui lòng sửa khai báo trước khi nhập thêm.", "FLOCK_COMPOSITION_INVALID");
        }
        if (seen.contains(FlockGender.MIXED)) throw new BadRequestException("Lứa đã có đàn Xô. Không thể nhập thêm đàn vào lứa này.", "FLOCK_GENDER_MIXED");
        if (seen.contains(FlockGender.MALE) && seen.contains(FlockGender.FEMALE)) throw new BadRequestException("Lứa đã đủ đàn Trống và Mái. Không thể nhập thêm đàn.", "FLOCK_GENDER_FULL");
        if (gender == FlockGender.MIXED && !existing.isEmpty()) throw new BadRequestException("Không thể nhập đàn Xô vào lứa đã có đàn Trống hoặc Mái.", "FLOCK_GENDER_MIXED");
        if (seen.contains(gender)) {
            String label = gender == FlockGender.MALE ? "Trống" : gender == FlockGender.FEMALE ? "Mái" : "Xô";
            throw new BadRequestException("Lứa đã có một đàn " + label + ". Mỗi giới tính chỉ được nhập tối đa một đàn.", "FLOCK_GENDER_DUPLICATE");
        }
    }

    /**
     * Tách / chuyển một phần đàn sang chuồng khác (ví dụ gà lớn cần giãn mật độ: 4.000 con tách 2.000 sang chuồng trống).
     * Chuồng đích đang có lứa thì nhập vào lứa đó; chuồng trống thì tự mở lứa mới từ ngày chuyển. Tổng số con toàn trại không đổi.
     */
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'cycle.manage') and @permissionScope.flock(@rolePermissions.currentAuthentication(), #flockId) and @permissionScope.barn(@rolePermissions.currentAuthentication(), #request.targetBarnId())")
    public FlockResponse transfer(Long flockId, FlockTransferRequest request, String user) {
        Flock unlockedSource = requireActive(flockId);
        FarmingCycle sourceCycle = unlockedSource.getCycle();
        Barn sourceBarnUnlocked = sourceCycle.getBarn();
        Barn targetUnlocked = barnService.find(request.targetBarnId());
        if (targetUnlocked.getId().equals(sourceBarnUnlocked.getId())) {
            throw new BadRequestException("Hãy chọn chuồng đích khác chuồng đang nuôi đàn.", "TRANSFER_SAME_BARN");
        }
        // Acquire barn locks in deterministic ID order to avoid deadlocks across concurrent transfers.
        Barn sourceBarn;
        Barn target;
        if (sourceBarnUnlocked.getId() < targetUnlocked.getId()) {
            sourceBarn = lockBarn(sourceBarnUnlocked);
            target = lockBarn(targetUnlocked);
        } else {
            target = lockBarn(targetUnlocked);
            sourceBarn = lockBarn(sourceBarnUnlocked);
        }
        Flock source = requireActiveForUpdate(flockId);
        sourceCycle = source.getCycle();
        java.util.Optional<FarmingCycle> runningCycle = cycleRepository.findFirstByBarnIdAndStatus(target.getId(), CycleStatus.ACTIVE);
        int quantity = request.quantity();
        checkStock(source, quantity);
        checkCapacity(target, quantity);
        LocalDate date = request.transferDate();
        checkDate(sourceCycle, date, "Ngày chuyển đàn");
        runningCycle.ifPresent(cycle -> checkDate(cycle, date, "Ngày chuyển đàn"));
        checkNotBeforeImport(source, date);
        final FarmingCycle effectiveSourceCycle = sourceCycle;
        FarmingCycle targetCycle = runningCycle.orElseGet(() -> cycleService.openForTransfer(target, date, effectiveSourceCycle));
        cycleService.carryWithFlock(sourceCycle, targetCycle, quantity);
        // Lứa mới mở cho đàn tách sang: mang theo lịch sử cân để cân nặng và biểu đồ tăng trọng giống đàn gốc.
        if (runningCycle.isEmpty()) copyWeightHistory(sourceCycle, targetCycle, date, request.avgWeight(), user);

        BigDecimal avgWeight = request.avgWeight() != null ? request.avgWeight() : currentAvgWeight(source, date);
        BigDecimal weight = weightOf(avgWeight, quantity);
        Flock moved = new Flock();
        moved.setCycle(targetCycle);
        moved.setName(request.name() == null || request.name().isBlank() ? source.getName() : FarmAreaService.normalizeName(request.name()));
        moved.setGender(source.getGender());
        // The moved birds keep their breed program and therefore their feeding / vaccination schedule.
        moved.setProgram(source.getProgram());
        moved.setSourceType(FlockSource.TRANSFER);
        moved.setSourceNote("Chuyển từ " + sourceBarn.getName() + " (" + flockCode(source) + ")");
        moved.setSourceFlock(source);
        moved.setImportDate(date);
        moved.setAgeAtImport(ageOn(source, date));
        moved.setImportQuantity(quantity);
        moved.setImportAvgWeight(avgWeight);
        // Giá vốn con giống đi theo đàn, nên chi phí chuyển sang lứa đích đúng theo tỷ lệ số con.
        moved.setUnitPrice(source.getUnitPrice());
        moved.setQuantity(quantity);
        moved.setStatus(FlockStatus.ACTIVE);
        moved.setNote(clean(request.note()));
        repository.save(moved);

        String note = clean(request.note());
        record(source, FlockMovementType.TRANSFER_OUT, date, quantity, weight, null, moved, note, user);
        record(moved, FlockMovementType.TRANSFER_IN, date, quantity, weight, null, source, note, user);
        decrease(source, quantity);
        target.setCurrentQuantity(target.getCurrentQuantity() + quantity);
        return flockResponse(moved, today(), true);
    }

    /**
     * Gắn hoặc đổi chương trình nuôi của đàn (ví dụ đàn nhập trước khi có chương trình). Lịch cám / vắc-xin tính theo ngày tuổi hiện tại,
     * nên không cho gắn chương trình ngắn hơn tuổi của đàn.
     */
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'cycle.manage') and @permissionScope.flock(@rolePermissions.currentAuthentication(), #flockId)")
    public FlockResponse assignProgram(Long flockId, FlockProgramRequest request) {
        Flock original = requireActive(flockId);
        lockBarn(original.getCycle().getBarn());
        Flock flock = requireActiveForUpdate(flockId);
        FarmingProgram program = programService.find(request.programId());
        checkProgramFits(flock, program);
        flock.setProgram(program);
        return flockResponse(flock, today(), true);
    }

    /** Gắn cùng một chương trình nuôi cho tất cả đàn đang nuôi của lứa; đàn nào quá tuổi chương trình thì không gắn đàn nào. */
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'cycle.manage') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public List<FlockResponse> assignProgramToCycle(Long cycleId, FlockProgramRequest request) {
        FarmingCycle cycle = cycleService.requireActive(cycleId);
        lockBarn(cycle.getBarn());
        entityManager.refresh(cycle);
        cycleService.requireActive(cycleId);
        List<Flock> locked = repository.findAllByCycleIdForUpdate(cycleId);
        locked.forEach(entityManager::refresh);
        FarmingProgram program = programService.find(request.programId());
        List<Flock> flocks = locked.stream()
                .filter(flock -> flock.getStatus() == FlockStatus.ACTIVE).toList();
        if (flocks.isEmpty()) {
            throw new BadRequestException("Lứa nuôi chưa có đàn đang nuôi để gắn chương trình.", "CYCLE_NO_ACTIVE_FLOCK");
        }
        flocks.forEach(flock -> checkProgramFits(flock, program));
        flocks.forEach(flock -> flock.setProgram(program));
        return flocks.stream().map(flock -> flockResponse(flock, today(), true)).toList();
    }

    /** Lịch chương trình tính theo ngày tuổi hiện tại, nên chương trình phải dài hơn tuổi của đàn. */
    private static void checkProgramFits(Flock flock, FarmingProgram program) {
        int age = ageOn(flock, today());
        if (age > program.getDurationDays()) {
            throw new BadRequestException("Đàn " + flockCode(flock) + " đã " + age + " ngày tuổi, vượt thời gian nuôi " + program.getDurationDays()
                    + " ngày của chương trình " + program.getName() + ".", "FLOCK_PROGRAM_TOO_SHORT");
        }
    }

    /** Chuồng đang nuôi đàn, để kiểm tra công nhân có phụ trách chuồng đó không. */
    @Transactional(readOnly = true)
    public Long barnIdOf(Long flockId) {
        return repository.findById(flockId).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đàn."))
                .getCycle().getBarn().getId();
    }

    /** Ghi hao hụt (chết) hoặc loại thải. */
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.write') and @permissionScope.flock(@rolePermissions.currentAuthentication(), #flockId)")
    public FlockMovementResponse recordLoss(Long flockId, FlockLossRequest request, String user) {
        if (request.type() != FlockMovementType.DEATH && request.type() != FlockMovementType.CULL) {
            throw new BadRequestException("Chỉ ghi nhận hao hụt (chết) hoặc loại thải.", "FLOCK_LOSS_TYPE");
        }
        Flock original = requireActive(flockId);
        Barn barn = lockBarn(original.getCycle().getBarn());
        Flock flock = requireActiveForUpdate(flockId);
        checkStock(flock, request.quantity());
        checkDate(flock.getCycle(), request.movementDate(), "Ngày ghi nhận");
        checkNotBeforeImport(flock, request.movementDate());
        FlockMovement movement = record(flock, request.type(), request.movementDate(), request.quantity(), request.weightKg(), null, null,
                clean(request.note()), user);
        if (request.photoUrls() != null && !request.photoUrls().isEmpty()) {
            List<String> safeUrls = request.photoUrls().stream()
                    .filter(java.util.Objects::nonNull)
                    .map(String::trim)
                    .filter(url -> !url.isBlank())
                    .peek(url -> {
                        if (!(url.startsWith("/img/") || url.startsWith("https://") || url.startsWith("http://"))) {
                            throw new BadRequestException("Đường dẫn ảnh hao hụt không hợp lệ.");
                        }
                    })
                    .toList();
            if (!safeUrls.isEmpty()) {
                movement.setPhotoUrls(String.join("\n", safeUrls));
            }
        }
        decrease(flock, barn, request.quantity());
        notifyCriticalLossIfNeeded(flock, request);
        return movementResponse(movement, false);
    }

    private void notifyCriticalLossIfNeeded(Flock flock, FlockLossRequest request) {
        if (request.type() != FlockMovementType.DEATH) return;
        Barn barn = flock.getCycle().getBarn();
        int beforeBarnQty = Math.max(1, barn.getCurrentQuantity() + request.quantity());
        BigDecimal pct = BigDecimal.valueOf(request.quantity() * 100L)
                .divide(BigDecimal.valueOf(beforeBarnQty), 2, RoundingMode.HALF_UP);
        if (request.quantity() >= 5 || pct.compareTo(CRITICAL_LOSS_RATE_PERCENT) >= 0) {
            try {
                String areaName = barn.getArea() != null ? barn.getArea().getName() : "";
                String locationLabel = areaName.isBlank() ? barn.getName() : barn.getName() + " (" + areaName + ")";
                webPushService.sendIoTAlertToAuthorizedUsers(
                        barn,
                        "Cảnh báo hao hụt đàn · " + barn.getName(),
                        "Ghi nhận " + request.quantity() + " con chết tại " + locationLabel + " (" + pct + "% đàn).",
                        "CRITICAL",
                        "/barns/" + barn.getId()
                );
            } catch (Exception ex) {
                log.warn("Failed to dispatch Web Push mortality alert for barn {}: {}", barn.getId(), ex.getMessage());
            }
        }
    }

    /** Xuất bán / thu hoạch, ghi doanh thu theo khối lượng và đơn giá. */
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'cycle.harvest') and @permissionScope.flock(@rolePermissions.currentAuthentication(), #flockId)")
    public FlockMovementResponse harvest(Long flockId, FlockHarvestRequest request, String user) {
        Flock original = requireActive(flockId);
        Barn barn = lockBarn(original.getCycle().getBarn());
        Flock flock = requireActiveForUpdate(flockId);
        checkStock(flock, request.quantity());
        checkDate(flock.getCycle(), request.movementDate(), "Ngày xuất bán");
        checkNotBeforeImport(flock, request.movementDate());
        FlockMovement movement = record(flock, FlockMovementType.HARVEST, request.movementDate(), request.quantity(), request.weightKg(),
                request.unitPrice(), null, clean(request.note()), user);
        decrease(flock, barn, request.quantity());
        return movementResponse(movement, true);
    }

    // ---------------------------------------------------------------- rules

    /** Đàn nhập sau không được cách đàn nhập đầu tiên của lứa quá {@link CycleService#MAX_IMPORT_SPREAD_DAYS} ngày. */
    private void checkImportWindow(FarmingCycle cycle, LocalDate date, List<Flock> existing, boolean enforceDeadline) {
        List<LocalDate> imports = existing.stream()
                .filter(f -> f.getSourceType() == FlockSource.PURCHASE).map(Flock::getImportDate).toList();
        if (imports.isEmpty()) return;
        LocalDate first = imports.get(0).isBefore(date) ? imports.get(0) : date;
        LocalDate last = imports.get(imports.size() - 1).isAfter(date) ? imports.get(imports.size() - 1) : date;
        if (ChronoUnit.DAYS.between(first, last) > MAX_IMPORT_SPREAD_DAYS) {
            throw new BadRequestException("Các đàn trong một lứa phải nhập cách nhau không quá " + MAX_IMPORT_SPREAD_DAYS
                    + " ngày (đàn đầu tiên nhập ngày " + format(imports.get(0)) + "). Hãy khai báo lứa nuôi mới cho đàn này.", "FLOCK_IMPORT_WINDOW");
        }
        LocalDate deadline = imports.get(0).plusDays(MAX_IMPORT_SPREAD_DAYS);
        if (enforceDeadline && LocalDate.now(importClock).isAfter(deadline)) {
            throw new BadRequestException("Đã hết hạn nhập đàn vào lứa này. Hạn nhập thêm đến ngày " + format(deadline)
                    + ". Chỉ được nhập thêm trong 3 ngày kể từ lần nhập đàn đầu tiên.", "FLOCK_IMPORT_CLOSED");
        }
    }

    /** Ngày tuổi lúc nhập của các đàn trong cùng một chuồng/lứa không được chênh lệch quá {@link CycleService#MAX_IMPORT_SPREAD_DAYS} ngày. */
    private void checkAgeSpread(List<Flock> all, LocalDate importDate, int ageAtImport) {
        List<Flock> existing = all.stream().filter(f -> f.getSourceType() == FlockSource.PURCHASE).toList();
        if (existing.isEmpty()) existing = all;
        if (existing.isEmpty()) return;

        LocalDate newHatch = importDate.minusDays(ageAtImport - 1L);
        LocalDate minHatch = newHatch;
        LocalDate maxHatch = newHatch;
        for (Flock f : existing) {
            LocalDate hatch = f.getImportDate().minusDays(f.getAgeAtImport() - 1L);
            if (hatch.isBefore(minHatch)) minHatch = hatch;
            if (hatch.isAfter(maxHatch)) maxHatch = hatch;
        }
        if (ChronoUnit.DAYS.between(minHatch, maxHatch) > MAX_IMPORT_SPREAD_DAYS) {
            LocalDate firstHatch = existing.get(0).getImportDate().minusDays(existing.get(0).getAgeAtImport() - 1L);
            long expectedAge = ChronoUnit.DAYS.between(firstHatch, importDate) + 1;
            long minAllowed = Math.max(1, expectedAge - MAX_IMPORT_SPREAD_DAYS);
            long maxAllowed = Math.min(365, expectedAge + MAX_IMPORT_SPREAD_DAYS);
            throw new BadRequestException(
                    "Ngày tuổi lúc nhập chênh lệch quá " + MAX_IMPORT_SPREAD_DAYS
                            + " ngày so với đàn đầu tiên (cho phép " + minAllowed + "–" + maxAllowed
                            + " ngày tuổi vào ngày " + format(importDate) + "). Hãy khai báo lứa nuôi mới.",
                    "FLOCK_AGE_SPREAD");
        }
    }

    private static void checkCapacity(Barn barn, int quantity) {
        int room = barn.getCapacity() - barn.getCurrentQuantity();
        if (quantity > room) {
            throw new BadRequestException("Chuồng " + barn.getName() + " chỉ còn chỗ cho " + Math.max(room, 0) + " con (sức chứa "
                    + barn.getCapacity() + ", đang nuôi " + barn.getCurrentQuantity() + ").", "FLOCK_OVER_CAPACITY");
        }
    }

    private static void checkStock(Flock flock, int quantity) {
        if (quantity > flock.getQuantity()) {
            throw new BadRequestException("Đàn " + flockCode(flock) + " chỉ còn " + flock.getQuantity() + " con.", "FLOCK_INSUFFICIENT");
        }
    }

    private static void checkNotBeforeImport(Flock flock, LocalDate date) {
        if (date.isBefore(flock.getImportDate())) {
            throw new BadRequestException("Ngày ghi nhận không được trước ngày nhập đàn (" + format(flock.getImportDate()) + ").", "FLOCK_DATE_BEFORE_IMPORT");
        }
    }

    private Flock requireActive(Long flockId) {
        Flock flock = repository.findById(flockId).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đàn."));
        cycleService.requireActive(flock.getCycle().getId());
        if (flock.getStatus() != FlockStatus.ACTIVE) {
            throw new BadRequestException("Đàn " + flockCode(flock) + " đã hết tồn và được lưu trữ.", "FLOCK_ARCHIVED");
        }
        return flock;
    }

    private Flock requireActiveForUpdate(Long flockId) {
        Flock flock = repository.findByIdForUpdate(flockId)
                .or(() -> repository.findById(flockId))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đàn."));
        if (entityManager != null && entityManager.contains(flock)) {
            entityManager.refresh(flock);
            entityManager.refresh(flock.getCycle());
        }
        cycleService.requireActive(flock.getCycle().getId());
        if (flock.getStatus() != FlockStatus.ACTIVE) {
            throw new BadRequestException("Đàn " + flockCode(flock) + " đã hết tồn và được lưu trữ.", "FLOCK_ARCHIVED");
        }
        return flock;
    }

    private Barn lockBarn(Barn barn) {
        if (barn == null || barn.getId() == null || barnRepository == null) {
            return barn;
        }
        Barn locked = barnRepository.findByIdForUpdate(barn.getId()).orElse(barn);
        if (entityManager != null && entityManager.contains(locked)) {
            entityManager.refresh(locked);
        }
        return locked;
    }

    /** Sao các lần cân đến ngày chuyển sang lứa mới; có nhập cân lúc chuyển thì thêm một lần cân đúng ngày đó. */
    private void copyWeightHistory(FarmingCycle from, FarmingCycle to, LocalDate date, BigDecimal weighedAtMove, String user) {
        weightRepository.findAllByCycleIdOrderBySampleDateDescIdDesc(from.getId()).stream().filter(sample -> !sample.getSampleDate().isAfter(date)).forEach(sample -> {
            WeightSample copy = new WeightSample();
            copy.setCycle(to);
            copy.setSampleDate(sample.getSampleDate());
            copy.setAvgWeightKg(sample.getAvgWeightKg());
            copy.setSampleSize(sample.getSampleSize());
            copy.setNote(sample.getNote());
            copy.setCreatedBy(sample.getCreatedBy());
            weightRepository.save(copy);
        });
        if (weighedAtMove != null) {
            WeightSample atMove = new WeightSample();
            atMove.setCycle(to);
            atMove.setSampleDate(date);
            atMove.setAvgWeightKg(weighedAtMove);
            atMove.setNote("Cân lúc tách đàn");
            atMove.setCreatedBy(user);
            weightRepository.save(atMove);
        }
    }

    /** Latest weighing of the cycle up to the date, otherwise the weight the flock arrived with. */
    private BigDecimal currentAvgWeight(Flock flock, LocalDate date) {
        return weightRepository.findAllByCycleIdOrderBySampleDateDescIdDesc(flock.getCycle().getId()).stream()
                .filter(sample -> !sample.getSampleDate().isAfter(date)).findFirst()
                .map(WeightSample::getAvgWeightKg).orElse(flock.getImportAvgWeight());
    }

    private void decrease(Flock flock, int quantity) {
        decrease(flock, flock.getCycle().getBarn(), quantity);
    }

    private void decrease(Flock flock, Barn barn, int quantity) {
        flock.setQuantity(flock.getQuantity() - quantity);
        if (flock.getQuantity() == 0) flock.setStatus(FlockStatus.ARCHIVED);
        barn.setCurrentQuantity(barn.getCurrentQuantity() - quantity);
    }

    private static BigDecimal weightOf(BigDecimal avgWeight, int quantity) {
        return avgWeight.multiply(BigDecimal.valueOf(quantity)).setScale(3, RoundingMode.HALF_UP);
    }

    private FlockMovement record(Flock flock, FlockMovementType type, LocalDate date, int quantity, BigDecimal weightKg,
                                 BigDecimal unitPrice, Flock related, String note, String user) {
        FlockMovement movement = new FlockMovement();
        movement.setFlock(flock);
        movement.setType(type);
        movement.setMovementDate(date);
        movement.setQuantity(quantity);
        movement.setWeightKg(weightKg);
        movement.setUnitPrice(unitPrice);
        movement.setRelatedFlock(related);
        movement.setNote(note);
        movement.setCreatedBy(user);
        return movementRepository.save(movement);
    }
}
