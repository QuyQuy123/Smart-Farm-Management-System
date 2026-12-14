package com.farmshift.backendFarmShift.repository;
import com.farmshift.backendFarmShift.entity.RolePermissionAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface RolePermissionAuditRepository extends JpaRepository<RolePermissionAudit,Long> {
    List<RolePermissionAudit> findTop30ByOrderByChangedAtDescIdDesc();
}
