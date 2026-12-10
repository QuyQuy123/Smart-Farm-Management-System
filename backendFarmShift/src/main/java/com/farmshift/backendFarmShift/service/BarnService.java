package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.dto.request.BarnRequest;
import com.farmshift.backendFarmShift.dto.response.BarnResponse;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import com.farmshift.backendFarmShift.repository.BarnRepository;
import com.farmshift.backendFarmShift.repository.BarnWorkerRepository;
import com.farmshift.backendFarmShift.repository.FarmingCycleRepository;
import com.farmshift.backendFarmShift.repository.WorkTaskCheckRepository;
import com.farmshift.backendFarmShift.repository.WorkTaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BarnService {
    private final BarnRepository repository;
    private final FarmAreaService areaService;
    private final FarmingCycleRepository cycleRepository;
    private final BarnWorkerRepository barnWorkerRepository;
    private final WorkTaskRepository workTaskRepository;
    private final WorkTaskCheckRepository workTaskCheckRepository;
    private final BarnResponsibilityService responsibilities;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.farmshift.backendFarmShift.service.ai.DynamicVietnameseSpeechNormalizer speechNormalizer;

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.view')")
    public List<BarnResponse> list(Long areaId) {
        return list(areaId, null);
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.view')")
    public List<BarnResponse> list(Long areaId, String workerEmail) {
        List<Barn> barns = areaId == null ? repository.findAllByOrderByCreatedAtAscIdAsc()
                : repository.findAllByAreaIdOrderByCreatedAtAscIdAsc(areaService.find(areaId).getId());
        if (workerEmail != null && !workerEmail.isBlank()) {
            java.util.Set<Long> assigned = responsibilities.assignedBarnIdsOf(workerEmail);
            barns = barns.stream().filter(b -> assigned.contains(b.getId())).toList();
        }
        Map<Long, Long> activeCycles = cycleRepository.findAllByStatus(CycleStatus.ACTIVE).stream()
                .collect(Collectors.toMap(cycle -> cycle.getBarn().getId(), FarmingCycle::getId, (first, second) -> first));
        return barns.stream().map(barn -> response(barn, activeCycles.get(barn.getId()))).toList();
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.view')")
    public BarnResponse get(Long id) {
        return get(id, null);
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.view')")
    public BarnResponse get(Long id, String workerEmail) {
        if (workerEmail != null && !workerEmail.isBlank()) {
            java.util.Set<Long> assigned = responsibilities.assignedBarnIdsOf(workerEmail);
            if (!assigned.contains(id)) {
                throw new ConflictException("Bạn không phụ trách chuồng này. Liên hệ chủ trại để được phân công.", "BARN_NOT_ASSIGNED", null);
            }
        }
        Barn barn = find(id);
        return response(barn, activeCycleId(id));
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.manage') and @permissionScope.area(@rolePermissions.currentAuthentication(), #request.areaId())")
    public BarnResponse create(BarnRequest request) {
        return save(new Barn(), request);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.manage') and @permissionScope.barn(@rolePermissions.currentAuthentication(), #id)")
    public BarnResponse update(Long id, BarnRequest request) {
        return save(find(id), request);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'farm.manage') and @permissionScope.barn(@rolePermissions.currentAuthentication(), #id)")
    public void delete(Long id) {
        Barn barn = find(id);
        if (barn.getCurrentQuantity() > 0) {
            throw new ConflictException("Chuồng " + barn.getName() + " đang nuôi " + barn.getCurrentQuantity()
                    + " con. Hãy xuất bán hoặc chuyển hết vật nuôi trước khi xóa chuồng.", "BARN_NOT_EMPTY", null);
        }
        if (cycleRepository.existsByBarnId(id)) {
            throw new ConflictException("Chuồng " + barn.getName() + " đã có lịch sử lứa nuôi nên không thể xóa để giữ số liệu các lứa đã nuôi.",
                    "BARN_HAS_CYCLES", null);
        }
        // Phân công và việc giao của chuồng chỉ có nghĩa khi chuồng còn tồn tại.
        workTaskCheckRepository.deleteAllByTaskBarnId(id);
        workTaskRepository.deleteAllByBarnId(id);
        barnWorkerRepository.deleteAllByBarnId(id);
        repository.delete(barn);
    }

    Barn find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy chuồng."));
    }

    private Long activeCycleId(Long barnId) {
        return cycleRepository.findFirstByBarnIdAndStatus(barnId, CycleStatus.ACTIVE).map(FarmingCycle::getId).orElse(null);
    }

    private BarnResponse save(Barn barn, BarnRequest request) {
        FarmArea area = areaService.find(request.areaId());
        boolean creating = barn.getId() == null;
        Long activeCycle = creating ? null : activeCycleId(barn.getId());
        validate(barn, request, area, activeCycle);
        String name = FarmAreaService.normalizeName(request.name());
        String key = name.toLowerCase(Locale.ROOT);
        boolean duplicate = creating ? repository.existsByAreaIdAndNameKey(area.getId(), key)
                : repository.existsByAreaIdAndNameKeyAndIdNot(area.getId(), key, barn.getId());
        if (duplicate) throw duplicateName(area);
        barn.setArea(area);
        barn.setName(name);
        barn.setNameKey(key);
        // New barns wait for a cycle; afterwards the status follows the cycle (see CycleService).
        if (creating) barn.setStatus(BarnStatus.INACTIVE);
        barn.setCapacity(request.capacity());
        barn.setAreaM2(request.areaM2());
        barn.setDescription(request.description() == null ? "" : request.description().strip());
        try {
            BarnResponse saved = response(repository.saveAndFlush(barn), activeCycle);
            if (speechNormalizer != null) speechNormalizer.evictLexiconCache();
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw duplicateName(area);
        }
    }

    /** A barn running a cycle must stay in its area, and its capacity must cover the animals it holds. */
    private void validate(Barn barn, BarnRequest request, FarmArea area, Long activeCycle) {
        int current = barn.getCurrentQuantity();
        if (request.capacity() < current) {
            throw new BadRequestException("Sức chứa tối đa (" + request.capacity() + ") nhỏ hơn số con đang nuôi (" + current + ").",
                    "BARN_CAPACITY_BELOW_STOCK");
        }
        if (activeCycle == null) return;
        if (!barn.getArea().getId().equals(area.getId())) {
            throw new BadRequestException("Chuồng đang có lứa nuôi nên không thể chuyển sang khu khác.", "BARN_ACTIVE_CYCLE_MOVE");
        }
    }

    private ConflictException duplicateName(FarmArea area) {
        return new ConflictException("Tên chuồng đã tồn tại trong " + area.getName() + ".", "BARN_DUPLICATE", "name");
    }

    static BarnResponse response(Barn barn, Long activeCycleId) {
        FarmArea area = barn.getArea();
        return new BarnResponse(barn.getId(), String.format(Locale.ROOT, "CH%06d", barn.getId()), area.getId(), area.getName(),
                barn.getName(), barn.getStatus(), barn.getCapacity(),
                barn.getCurrentQuantity(), barn.getAreaM2(), barn.getDescription(), activeCycleId,
                barn.getCreatedAt(), barn.getUpdatedAt());
    }
}
