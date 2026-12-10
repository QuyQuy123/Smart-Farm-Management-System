package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.dto.request.FarmAreaRequest;
import com.farmshift.backendFarmShift.dto.response.FarmAreaResponse;
import com.farmshift.backendFarmShift.entity.Barn;
import com.farmshift.backendFarmShift.entity.BarnStatus;
import com.farmshift.backendFarmShift.entity.FarmArea;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import com.farmshift.backendFarmShift.repository.BarnRepository;
import com.farmshift.backendFarmShift.repository.FarmAreaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.text.Normalizer;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FarmAreaService {
    /** Chỉ số môi trường có thể theo dõi, theo thứ tự hiển thị. */
    public static final List<String> ENVIRONMENT_METRICS = List.of("HUMIDITY", "TEMPERATURE");
    /** Chỉ số vật nuôi có thể theo dõi, theo thứ tự hiển thị. */
    public static final List<String> ANIMAL_METRICS = List.of("WEIGHT", "LOSS", "MANURE", "ANIMAL_PHOTO", "DEAD_PHOTO", "NOTE");

    private final FarmAreaRepository repository;
    private final BarnRepository barnRepository;
    private final AreaWarehouseService areaWarehouses;
    private final com.farmshift.backendFarmShift.repository.WarehouseCategoryRepository warehouseCategoryRepository;
    private final BarnResponsibilityService responsibilities;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.farmshift.backendFarmShift.service.ai.DynamicVietnameseSpeechNormalizer speechNormalizer;

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.view')")
    public List<FarmAreaResponse> list() {
        return list(null);
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.view')")
    public List<FarmAreaResponse> list(String workerEmail) {
        if (workerEmail == null || workerEmail.isBlank()) {
            List<FarmArea> areas = repository.findAll(Sort.by(Sort.Direction.ASC, "createdAt", "id"));
            Map<Long, long[]> summaries = summaries();
            Map<Long, List<FarmAreaResponse.WarehouseRef>> warehousesByArea = loadWarehousesByArea(areas);
            return areas.stream()
                    .map(area -> response(area, summaries.get(area.getId()), warehousesByArea.getOrDefault(area.getId(), List.of())))
                    .toList();
        }

        Set<Long> assignedBarnIds = responsibilities.assignedBarnIdsOf(workerEmail);
        List<Barn> assignedBarns = assignedBarnIds.isEmpty() ? List.of() : barnRepository.findAllById(assignedBarnIds);
        Set<Long> areaIdsWithAssignedBarns = assignedBarns.stream().map(b -> b.getArea().getId()).collect(Collectors.toSet());

        List<FarmArea> filteredAreas = repository.findAll(Sort.by(Sort.Direction.ASC, "createdAt", "id")).stream()
                .filter(area -> areaIdsWithAssignedBarns.contains(area.getId())
                        || (area.getWorkers() != null && area.getWorkers().stream().anyMatch(w -> w.getEmail().equalsIgnoreCase(workerEmail))))
                .toList();
        Map<Long, List<FarmAreaResponse.WarehouseRef>> warehousesByArea = loadWarehousesByArea(filteredAreas);
        return filteredAreas.stream()
                .map(area -> {
                    List<Barn> barnsInArea = assignedBarns.stream().filter(b -> b.getArea().getId().equals(area.getId())).toList();
                    long totalBarns = barnsInArea.size();
                    long activeBarns = barnsInArea.stream().filter(b -> b.getStatus() == BarnStatus.ACTIVE).count();
                    long animalCount = barnsInArea.stream().mapToLong(Barn::getCurrentQuantity).sum();
                    long totalCapacity = barnsInArea.stream().mapToLong(Barn::getCapacity).sum();
                    return response(area, new long[]{totalBarns, activeBarns, animalCount, totalCapacity},
                            warehousesByArea.getOrDefault(area.getId(), List.of()));
                })
                .toList();
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.view')")
    public FarmAreaResponse get(Long id) {
        return get(id, null);
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.view')")
    public FarmAreaResponse get(Long id, String workerEmail) {
        FarmArea area = find(id);
        if (workerEmail != null && !workerEmail.isBlank()) {
            Set<Long> assignedBarnIds = responsibilities.assignedBarnIdsOf(workerEmail);
            List<Barn> assignedBarns = assignedBarnIds.isEmpty() ? List.of() : barnRepository.findAllById(assignedBarnIds);
            boolean isAssigned = assignedBarns.stream().anyMatch(b -> b.getArea().getId().equals(id))
                    || (area.getWorkers() != null && area.getWorkers().stream().anyMatch(w -> w.getEmail().equalsIgnoreCase(workerEmail)));
            if (!isAssigned) {
                throw new ConflictException("Bạn không phụ trách khu nuôi này. Liên hệ chủ trại để được phân công.", "AREA_NOT_ASSIGNED", null);
            }
            List<Barn> barnsInArea = assignedBarns.stream().filter(b -> b.getArea().getId().equals(id)).toList();
            long totalBarns = barnsInArea.size();
            long activeBarns = barnsInArea.stream().filter(b -> b.getStatus() == BarnStatus.ACTIVE).count();
            long animalCount = barnsInArea.stream().mapToLong(Barn::getCurrentQuantity).sum();
            long totalCapacity = barnsInArea.stream().mapToLong(Barn::getCapacity).sum();
            return response(area, new long[]{totalBarns, activeBarns, animalCount, totalCapacity});
        }
        return response(area, summaries().get(id));
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.manage')")
    public FarmAreaResponse create(FarmAreaRequest request) {
        warehouseCategoryRepository.findAllForUpdate();
        return save(new FarmArea(), request);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.manage') and @permissionScope.area(@rolePermissions.currentAuthentication(), #id)")
    public FarmAreaResponse update(Long id, FarmAreaRequest request) {
        warehouseCategoryRepository.findAllForUpdate();
        return save(find(id), request);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.manage') and @permissionScope.area(@rolePermissions.currentAuthentication(), #id)")
    public void delete(Long id) {
        warehouseCategoryRepository.findAllForUpdate();
        FarmArea area = find(id);
        long barns = barnRepository.countByAreaId(id);
        if (barns > 0) {
            throw new ConflictException("Khu nuôi đang có " + barns + " chuồng. Hãy xóa hoặc chuyển các chuồng sang khu khác trước khi xóa khu nuôi.",
                    "FARM_AREA_HAS_BARNS", null);
        }
        areaWarehouses.release(area);
        repository.delete(area);
    }

    FarmArea find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khu nuôi."));
    }

    static String normalizeName(String name) {
        return Normalizer.normalize(name.strip().replaceAll("\\s+", " "), Normalizer.Form.NFC);
    }

    private FarmAreaResponse save(FarmArea area, FarmAreaRequest request) {
        if (request.name() == null || request.name().isBlank()) {
            throw new BadRequestException("Vui lòng nhập tên khu nuôi.", "MSG07");
        }
        String name = normalizeName(request.name());
        if (name.length() > 150) {
            throw new BadRequestException("Tên khu nuôi không quá 150 ký tự.", "MSG07");
        }
        boolean usesDefaultWarehouses = (request.warehouseIds() == null || request.warehouseIds().isEmpty())
                && request.warehouseId() == null;
        if (usesDefaultWarehouses && AreaWarehouseService.name(name, AreaWarehouseService.MEDICINE).length() > 150) {
            throw new BadRequestException("Tên khu nuôi quá dài để tạo kho tự động. Phần tên sau chữ Khu không quá 140 ký tự; vui lòng rút ngắn tên hoặc chọn kho có sẵn.", "MSG07");
        }
        String key = name.toLowerCase(Locale.ROOT);
        boolean duplicate = area.getId() == null ? repository.existsByNameKey(key)
                : repository.existsByNameKeyAndIdNot(key, area.getId());
        if (duplicate) throw duplicateName();
        area.setName(name);
        area.setNameKey(key);
        area.setEnvironmentMetrics(String.join(",", metrics(request.environmentMetrics(), ENVIRONMENT_METRICS, "môi trường")));
        area.setAnimalMetrics(String.join(",", metrics(request.animalMetrics(), ANIMAL_METRICS, "vật nuôi")));
        area.setDescription(request.description() == null ? "" : request.description().strip());
        boolean created = area.getId() == null;
        FarmArea saved;
        try {
            saved = repository.saveAndFlush(area);
        } catch (DataIntegrityViolationException exception) {
            // Only a unique violation from saving the area represents a duplicate area name.
            Throwable cause = exception;
            while (cause != null) {
                if (cause instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState())) {
                    throw duplicateName();
                }
                cause = cause.getCause();
            }
            throw exception;
        }

        List<Long> selectedWarehouseIds = new ArrayList<>();
        if (request.warehouseIds() != null && !request.warehouseIds().isEmpty()) {
            selectedWarehouseIds.addAll(request.warehouseIds());
        } else if (request.warehouseId() != null) {
            selectedWarehouseIds.add(request.warehouseId());
        }

        if (request.warehouseIds() != null || request.warehouseId() != null) {
            List<com.farmshift.backendFarmShift.entity.WarehouseCategory> oldLinked = warehouseCategoryRepository.findAllByArea_Id(saved.getId());
            for (com.farmshift.backendFarmShift.entity.WarehouseCategory old : oldLinked) {
                if (!selectedWarehouseIds.contains(old.getId())) {
                    if (old.getArea() != null && old.getArea().getId().equals(saved.getId())) {
                        old.setArea(null);
                        warehouseCategoryRepository.save(old);
                    }
                    saved.getWarehouses().remove(old);
                }
            }
            List<com.farmshift.backendFarmShift.entity.WarehouseCategory> chosen = warehouseCategoryRepository.findAllById(selectedWarehouseIds);
            if (saved.getWarehouses() == null) {
                saved.setWarehouses(new ArrayList<>());
            }
            saved.getWarehouses().clear();
            saved.getWarehouses().addAll(chosen);
            saved = repository.saveAndFlush(saved);
            if (selectedWarehouseIds.isEmpty()) {
                // An explicit empty list requests the default dedicated feed and medicine warehouses.
                areaWarehouses.ensure(saved);
            }
        } else {
            // Mặc định: Mỗi khu có kho cám và kho thuốc riêng; đổi tên khu thì đổi tên kho theo.
            if (created || saved.getWarehouses() == null || saved.getWarehouses().isEmpty()) {
                areaWarehouses.ensure(saved);
            } else {
                areaWarehouses.rename(saved);
            }
        }
        FarmAreaResponse res = response(saved, summaries().get(saved.getId()));
        if (speechNormalizer != null) speechNormalizer.evictLexiconCache();
        return res;
    }

    /** Validates the selected metric codes and returns them de-duplicated in display order. */
    private List<String> metrics(List<String> selected, List<String> allowed, String label) {
        if (selected == null) return List.of();
        Set<String> codes = new HashSet<>();
        for (String code : selected) {
            if (code == null || !allowed.contains(code)) {
                throw new BadRequestException("Chỉ số theo dõi " + label + " không hợp lệ: " + code + ".", "FARM_AREA_INVALID_METRIC");
            }
            codes.add(code);
        }
        return allowed.stream().filter(codes::contains).toList();
    }

    private Map<Long, long[]> summaries() {
        Map<Long, long[]> result = new HashMap<>();
        for (Object[] row : barnRepository.summarizeByArea(BarnStatus.ACTIVE)) {
            result.put((Long) row[0], new long[]{toLong(row[1]), toLong(row[2]), toLong(row[3]), toLong(row[4])});
        }
        return result;
    }

    private static long toLong(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    private static List<String> split(String value) {
        return value == null || value.isBlank() ? List.of() : List.of(value.split(","));
    }

    private ConflictException duplicateName() {
        return new ConflictException("Tên khu nuôi đã tồn tại.", "FARM_AREA_DUPLICATE", "name");
    }

    private Map<Long, List<FarmAreaResponse.WarehouseRef>> loadWarehousesByArea(List<FarmArea> areas) {
        if (areas == null || areas.isEmpty()) {
            return Map.of();
        }
        List<Long> areaIds = areas.stream().map(FarmArea::getId).filter(Objects::nonNull).toList();
        if (areaIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<FarmAreaResponse.WarehouseRef>> grouped = new HashMap<>();
        Set<Long> seenPerArea = new HashSet<>();
        for (com.farmshift.backendFarmShift.entity.WarehouseCategory w : warehouseCategoryRepository.findAllByAreaIdIn(areaIds)) {
            var ref = new FarmAreaResponse.WarehouseRef(w.getId(), w.getName(), w.getKind());
            if (w.getArea() != null && w.getArea().getId() != null && areaIds.contains(w.getArea().getId())) {
                long aid = w.getArea().getId();
                long pairKey = aid * 1_000_003L + w.getId();
                if (seenPerArea.add(pairKey)) {
                    grouped.computeIfAbsent(aid, k -> new ArrayList<>()).add(ref);
                }
            }
            if (w.getAreas() != null) {
                for (FarmArea a : w.getAreas()) {
                    if (a != null && a.getId() != null && areaIds.contains(a.getId())) {
                        long aid = a.getId();
                        long pairKey = aid * 1_000_003L + w.getId();
                        if (seenPerArea.add(pairKey)) {
                            grouped.computeIfAbsent(aid, k -> new ArrayList<>()).add(ref);
                        }
                    }
                }
            }
        }
        return grouped;
    }

    private FarmAreaResponse response(FarmArea area, long[] summary) {
        List<FarmAreaResponse.WarehouseRef> warehouseRefs = warehouseCategoryRepository.findAllByArea_Id(area.getId()).stream()
                .map(w -> new FarmAreaResponse.WarehouseRef(w.getId(), w.getName(), w.getKind()))
                .toList();
        return response(area, summary, warehouseRefs);
    }

    private FarmAreaResponse response(FarmArea area, long[] summary, List<FarmAreaResponse.WarehouseRef> warehouseRefs) {
        long[] counts = summary == null ? new long[4] : summary;
        return new FarmAreaResponse(area.getId(), String.format(Locale.ROOT, "KN%06d", area.getId()), area.getName(),
                split(area.getEnvironmentMetrics()), split(area.getAnimalMetrics()),
                area.getDescription(), counts[0], counts[1], counts[2], counts[3], area.getCreatedAt(), area.getUpdatedAt(),
                warehouseRefs);
    }
}
