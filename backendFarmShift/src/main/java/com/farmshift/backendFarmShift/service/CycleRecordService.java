package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.dto.request.CycleExpenseRequest;
import com.farmshift.backendFarmShift.dto.request.FeedRecordRequest;
import com.farmshift.backendFarmShift.dto.request.WeightSampleRequest;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import com.farmshift.backendFarmShift.repository.CycleExpenseRepository;
import com.farmshift.backendFarmShift.repository.DailyTaskLogRepository;
import com.farmshift.backendFarmShift.repository.FeedRecordRepository;
import com.farmshift.backendFarmShift.repository.InternalStockVoucherRepository;
import com.farmshift.backendFarmShift.repository.WeightSampleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.farmshift.backendFarmShift.service.CycleService.checkDate;
import static com.farmshift.backendFarmShift.service.CycleService.clean;

/** Nhật ký hằng ngày của lứa: cám, cân mẫu, khoản chi bổ sung. Chỉ ghi được khi lứa đang nuôi. */
@Service
@Transactional
public class CycleRecordService {
    private final CycleService cycleService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private InternalStockVoucherRepository internalStockVoucherRepository;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.farmshift.backendFarmShift.repository.DiseaseTreatmentLogRepository diseaseTreatmentLogRepository;
    private final FeedRecordRepository feedRepository;
    private final WeightSampleRepository weightRepository;
    private final CycleExpenseRepository expenseRepository;
    private final DailyTaskLogRepository taskLogRepository;

    public CycleRecordService(CycleService cycleService, FeedRecordRepository feedRepository,
                              WeightSampleRepository weightRepository, CycleExpenseRepository expenseRepository,
                              DailyTaskLogRepository taskLogRepository) {
        this.cycleService = cycleService;
        this.feedRepository = feedRepository;
        this.weightRepository = weightRepository;
        this.expenseRepository = expenseRepository;
        this.taskLogRepository = taskLogRepository;
    }

    /** Dữ liệu sinh ra khi xác nhận phiếu việc phải hoàn tác ở phiếu việc để tồn kho được hoàn lại cùng lúc. */
    private static ConflictException fromDailyPlan(String label) {
        return new ConflictException(label + " này được ghi tự động từ phiếu việc hằng ngày. Hãy hoàn tác việc đó ở mục Việc hôm nay "
                + "để tồn kho được hoàn lại.", "RECORD_FROM_DAILY_PLAN", null);
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.write') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public Long addFeed(Long cycleId, FeedRecordRequest request, String user) {
        FarmingCycle cycle = cycleService.requireActiveForBarnWrite(cycleId);
        checkDate(cycle, request.recordDate(), "Ngày cho ăn");
        FeedRecord record = new FeedRecord();
        record.setCycle(cycle);
        record.setRecordDate(request.recordDate());
        record.setFeedName(FarmAreaService.normalizeName(request.feedName()));
        record.setQuantityKg(request.quantityKg());
        record.setUnitPrice(request.unitPrice());
        record.setNote(clean(request.note()));
        record.setCreatedBy(user);
        return feedRepository.save(record).getId();
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.undo') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public void deleteFeed(Long cycleId, Long id) {
        cycleService.requireActiveForBarnWrite(cycleId);
        if (taskLogRepository.existsByFeedRecordId(id)) throw fromDailyPlan("Nhật ký cám");
        feedRepository.delete(feedRepository.findByIdAndCycleId(id, cycleId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhật ký cám.")));
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.write') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public Long addWeight(Long cycleId, WeightSampleRequest request, String user) {
        FarmingCycle cycle = cycleService.requireActiveForBarnWrite(cycleId);
        checkDate(cycle, request.sampleDate(), "Ngày cân");
        WeightSample sample = new WeightSample();
        sample.setCycle(cycle);
        sample.setSampleDate(request.sampleDate());
        sample.setAvgWeightKg(request.avgWeightKg());
        sample.setSampleSize(request.sampleSize());
        sample.setNote(clean(request.note()));
        sample.setCreatedBy(user);
        return weightRepository.save(sample).getId();
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'journal.undo') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public void deleteWeight(Long cycleId, Long id) {
        cycleService.requireActiveForBarnWrite(cycleId);
        weightRepository.delete(weightRepository.findByIdAndCycleId(id, cycleId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lần cân mẫu.")));
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'expense.manage') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public Long addExpense(Long cycleId, CycleExpenseRequest request, String user) {
        FarmingCycle cycle = cycleService.requireActiveForBarnWrite(cycleId);
        checkDate(cycle, request.expenseDate(), "Ngày chi");
        CycleExpense expense = new CycleExpense();
        expense.setCycle(cycle);
        expense.setExpenseDate(request.expenseDate());
        expense.setCategory(request.category());
        expense.setAmount(request.amount());
        expense.setNote(clean(request.note()));
        expense.setCreatedBy(user);
        CycleExpense saved = expenseRepository.saveAndFlush(expense);
        return saved.getId();
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'expense.manage') and @permissionScope.cycle(@rolePermissions.currentAuthentication(), #cycleId)")
    public void deleteExpense(Long cycleId, Long id) {
        cycleService.requireActiveForBarnWrite(cycleId);
        if (taskLogRepository.existsByExpenseId(id)) throw fromDailyPlan("Khoản chi");
        if (internalStockVoucherRepository != null && internalStockVoucherRepository.existsByExpense_Id(id)) {
            throw new BadRequestException("Khoản chi này được tạo từ phiếu xuất kho nội bộ. Vui lòng hủy tại màn hình Xuất nhập nội bộ.", "EXPENSE_FROM_INTERNAL_VOUCHER");
        }
        if (diseaseTreatmentLogRepository != null && diseaseTreatmentLogRepository.existsByExpenseId(id)) {
            throw new ConflictException("Khoản chi này được tạo tự động từ sổ bệnh án. Vui lòng hoàn tác lần dùng thuốc trong Sổ bệnh án để tồn kho được hoàn lại.", "RECORD_FROM_DISEASE_LOG", null);
        }
        CycleExpense existing = expenseRepository.findByIdAndCycleId(id, cycleId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khoản chi."));
        expenseRepository.delete(existing);
    }
}
