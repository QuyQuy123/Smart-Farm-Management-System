package com.farmshift.backendFarmShift.security;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.BarnResponsibilityService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
@Component("permissionScope") @RequiredArgsConstructor
public class PermissionScope {
    private final BarnResponsibilityService responsibilities;
    private final FarmingCycleRepository cycles;
    private final FlockRepository flocks;
    private final BarnRepository barns;
    private final InventoryItemRepository inventory;
    private final org.springframework.beans.factory.ObjectProvider<com.farmshift.backendFarmShift.service.InventoryItemService> inventoryService;
    private boolean worker(Authentication auth) { return auth != null && auth.getAuthorities().stream().anyMatch(a -> RoleNames.FARM_WORKER.equals(a.getAuthority())); }
    public boolean barn(Authentication auth, Long id) { return !worker(auth) || (id != null && responsibilities.isWorkerOfBarn(auth.getName(),id)); }
    public boolean cycle(Authentication auth, Long id) { return !worker(auth) || (id != null && cycles.findById(id).map(c -> barn(auth,c.getBarn().getId())).orElse(false)); }
    public boolean flock(Authentication auth, Long id) { return !worker(auth) || (id != null && flocks.findById(id).map(f -> cycle(auth,f.getCycle().getId())).orElse(false)); }
    public boolean warehouse(Authentication auth, Long id) {
        return !worker(auth) || (id != null && inventoryService.getObject().allowedWarehouseIdsForWorker(auth.getName()).contains(id));
    }
    public boolean inventoryItem(Authentication auth, Long id) {
        return !worker(auth) || (id != null && inventory.findById(id).map(item -> warehouse(auth,item.getWarehouse().getId())).orElse(false));
    }
    public boolean area(Authentication auth, Long id) {
        if (!worker(auth)) return true;
        var ids = barns.findAll().stream().filter(b -> b.getArea().getId().equals(id)).map(b -> b.getId()).toList();
        return !ids.isEmpty() && responsibilities.assignedBarnIdsOf(auth.getName()).containsAll(ids);
    }
}
