package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.dto.request.WarehouseCategoryRequest;
import com.farmshift.backendFarmShift.dto.response.WarehouseCategoryResponse;
import com.farmshift.backendFarmShift.entity.WarehouseCategory;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import com.farmshift.backendFarmShift.repository.WarehouseCategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WarehouseCategoryService {
    private final WarehouseCategoryRepository repository;
    private final com.farmshift.backendFarmShift.repository.InventoryItemRepository inventory;
    private final com.farmshift.backendFarmShift.repository.ProductCategoryRepository productCategoryRepository;
    private final com.farmshift.backendFarmShift.repository.FarmAreaRepository farmAreas;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.farmshift.backendFarmShift.service.ai.DynamicVietnameseSpeechNormalizer speechNormalizer;

    public List<WarehouseCategoryResponse> list() {
        var counts = itemCounts();
        return repository.findAllWithAreasForReport().stream().sorted(warehouseOrder())
                .map(category -> response(category, counts.getOrDefault(category.getId(), 0L))).toList();
    }

    public List<WarehouseCategoryResponse> listForScope(Long areaId, java.util.Set<Long> allowedWarehouseIds, java.util.Set<Long> allowedAreaIds) {
        if (allowedWarehouseIds == null && areaId == null) {
            return list();
        }
        List<WarehouseCategory> all = repository.findAllWithAreasForReport().stream()
                .sorted(warehouseOrder())
                .toList();
        if (allowedWarehouseIds != null && areaId != null) {
            boolean areaAllowed = allowedAreaIds != null && allowedAreaIds.contains(areaId);
            boolean hasWarehouseInArea = all.stream().anyMatch(w -> allowedWarehouseIds.contains(w.getId()) && belongsToArea(w, areaId));
            if (!areaAllowed && !hasWarehouseInArea) {
                throw new org.springframework.security.access.AccessDeniedException("Bạn không có quyền xem kho của khu nuôi ngoài phạm vi phân công.");
            }
        }
        var counts = itemCounts();
        return all.stream()
                .filter(w -> allowedWarehouseIds == null || allowedWarehouseIds.contains(w.getId()))
                .filter(w -> areaId == null || belongsToArea(w, areaId))
                .map(category -> response(category, counts.getOrDefault(category.getId(), 0L)))
                .toList();
    }

    public WarehouseCategoryResponse get(Long id) { return response(repository.findByIdAndDeletedFalse(id).orElseThrow(() -> new ResourceNotFoundException("Kho đã được xóa hoặc không tồn tại."))); }

    public WarehouseCategoryResponse get(Long id, java.util.Set<Long> allowedWarehouseIds) {
        if (allowedWarehouseIds != null && !allowedWarehouseIds.contains(id)) {
            throw new org.springframework.security.access.AccessDeniedException("Bạn không có quyền xem kho ngoài phạm vi phân công.");
        }
        return get(id);
    }

    private static boolean belongsToArea(WarehouseCategory w, Long areaId) {
        if (w.getArea() != null && areaId.equals(w.getArea().getId())) {
            return true;
        }
        return w.getAreas() != null && w.getAreas().stream().anyMatch(a -> a != null && areaId.equals(a.getId()));
    }

    @Transactional
    public WarehouseCategoryResponse create(WarehouseCategoryRequest request) {
        return save(new WarehouseCategory(), request);
    }

    @Transactional
    public WarehouseCategoryResponse update(Long id, WarehouseCategoryRequest request) {
        repository.findAllForUpdate();
        var warehouse = find(id);
        if (warehouse.isDeleted()) throw new ResourceNotFoundException("Kho đã được xóa.");
        return save(warehouse, request);
    }

    @Transactional
    public void delete(Long id) { delete(id, null); }

    @Transactional
    public com.farmshift.backendFarmShift.dto.response.WarehouseDeletionResponse delete(Long id, Long replacementWarehouseId) {
        var active = repository.findAllForUpdate();
        var warehouse = find(id);
        if (warehouse.isDeleted()) return new com.farmshift.backendFarmShift.dto.response.WarehouseDeletionResponse(null, null, 0, true);
        var target = Boolean.TRUE.equals(warehouse.getGeneralWarehouse())
                ? active.stream().filter(w -> w.getId().equals(replacementWarehouseId) && !w.getId().equals(id)).findFirst()
                    .orElseThrow(() -> new ConflictException("Vui lòng chọn một kho khác làm Kho tổng thay thế trước khi xóa.", "WAREHOUSE_GENERAL_REQUIRED", null))
                : repository.findByGeneralWarehouseTrue()
                    .orElseThrow(() -> new ConflictException("Vui lòng thiết lập Kho tổng để nhận hàng trước khi xóa.", "WAREHOUSE_GENERAL_REQUIRED", null));
        if (Boolean.TRUE.equals(warehouse.getGeneralWarehouse())) {
            warehouse.setGeneralWarehouse(null);
            repository.flush();
            target.setGeneralWarehouse(true);
        }
        // Keep the exact receipt/allocation IDs and all stock values. Documents still refer to the original warehouse.
        int movedLots = inventory.relocateWarehouse(id, target);
        productCategoryRepository.relocateWarehouse(id, target);
        for (var area : farmAreas.findAllWithWarehousesBy()) {
            boolean direct = warehouse.getArea() != null && warehouse.getArea().getId().equals(area.getId());
            if (area.getWarehouses().removeIf(w -> w.getId().equals(id)) || direct) {
                if (area.getWarehouses().stream().noneMatch(w -> w.getId().equals(target.getId()))) area.getWarehouses().add(target);
            }
        }
        warehouse.getWorkers().clear();
        warehouse.setArea(null);
        warehouse.getAreas().clear();
        warehouse.setDeleted(true);
        warehouse.setNameKey("__deleted__" + id);
        repository.flush();
        if (speechNormalizer != null) speechNormalizer.evictLexiconCache();
        return new com.farmshift.backendFarmShift.dto.response.WarehouseDeletionResponse(target.getId(), target.getName(), movedLots, false);
    }

    private static java.util.Comparator<WarehouseCategory> warehouseOrder() {
        return java.util.Comparator.comparingInt(WarehouseCategory::getSortOrder)
                .thenComparing(WarehouseCategory::getCreatedAt, java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                .thenComparing(WarehouseCategory::getId);
    }

    @Transactional
    public List<WarehouseCategoryResponse> reorder(com.farmshift.backendFarmShift.dto.request.WarehouseOrderRequest request) {
        var all = repository.findAllForUpdate();
        var ids = new java.util.HashSet<>(request.warehouseIds());
        if (ids.size() != request.warehouseIds().size() || ids.size() != all.size()
                || !ids.equals(all.stream().map(WarehouseCategory::getId).collect(java.util.stream.Collectors.toSet())))
            throw new com.farmshift.backendFarmShift.exception.BadRequestException("Danh sách kho đã thay đổi hoặc thứ tự không hợp lệ. Vui lòng tải lại.", "MSG04");
        var byId = all.stream().collect(java.util.stream.Collectors.toMap(WarehouseCategory::getId, w -> w));
        for (int index = 0; index < request.warehouseIds().size(); index++) byId.get(request.warehouseIds().get(index)).setSortOrder(index);
        repository.flush();
        return list();
    }

    private WarehouseCategory find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục kho."));
    }

    private WarehouseCategoryResponse save(WarehouseCategory category, WarehouseCategoryRequest request) {
        var all = repository.findAllForUpdate();
        boolean isGeneral = Boolean.TRUE.equals(category.getGeneralWarehouse());
        if (isGeneral && Boolean.FALSE.equals(request.generalWarehouse()))
            throw new ConflictException("Vui lòng chọn kho khác làm Kho tổng trước.", "WAREHOUSE_GENERAL_REQUIRED", null);
        if (category.getId() == null) category.setSortOrder(all.stream().mapToInt(WarehouseCategory::getSortOrder).max().orElse(-1) + 1);
        if (Boolean.TRUE.equals(request.generalWarehouse()) || all.stream().noneMatch(w -> Boolean.TRUE.equals(w.getGeneralWarehouse()))) {
            all.stream().filter(w -> Boolean.TRUE.equals(w.getGeneralWarehouse()) && !java.util.Objects.equals(w.getId(), category.getId()))
                    .forEach(w -> w.setGeneralWarehouse(null));
            repository.flush();
            category.setGeneralWarehouse(true);
        }
        String name = Normalizer.normalize(request.name().strip(), Normalizer.Form.NFC);
        String key = name.toLowerCase(Locale.ROOT);
        boolean duplicate = category.getId() == null ? repository.existsByNameKey(key)
                : repository.existsByNameKeyAndIdNot(key, category.getId());
        if (duplicate) throw duplicateName();
        category.setName(name);
        category.setNameKey(key);
        category.setDescription(request.description() == null ? "" : request.description().strip());
        try {
            WarehouseCategoryResponse saved = response(repository.saveAndFlush(category));
            if (speechNormalizer != null) speechNormalizer.evictLexiconCache();
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw duplicateName();
        }
    }

    private ConflictException duplicateName() {
        return new ConflictException("Tên danh mục kho đã tồn tại.", "WAREHOUSE_CATEGORY_DUPLICATE", "name");
    }

    private java.util.Map<Long, Long> itemCounts() {
        var counts = new java.util.HashMap<Long, Long>();
        inventory.countItemsByWarehouse().forEach(row -> counts.put((Long) row[0], (Long) row[1]));
        return counts;
    }

    private WarehouseCategoryResponse response(WarehouseCategory category) {
        return response(category, inventory.countByWarehouse_Id(category.getId()));
    }

    private WarehouseCategoryResponse response(WarehouseCategory category, long itemCount) {
        Long areaId = category.getArea() != null ? category.getArea().getId()
                : (category.getAreas() != null && !category.getAreas().isEmpty() ? category.getAreas().get(0).getId() : null);
        String areaName = category.getArea() != null ? category.getArea().getName()
                : (category.getAreas() != null && !category.getAreas().isEmpty()
                ? category.getAreas().stream().map(com.farmshift.backendFarmShift.entity.FarmArea::getName).collect(java.util.stream.Collectors.joining(", "))
                : null);
        return new WarehouseCategoryResponse(category.getId(), String.format(Locale.ROOT, "DM%06d", category.getId()),
                category.getName(), category.getDescription(), itemCount, category.getCreatedAt(),
                areaId, areaName, category.getKind(), Boolean.TRUE.equals(category.getGeneralWarehouse()), category.getSortOrder());
    }
}
