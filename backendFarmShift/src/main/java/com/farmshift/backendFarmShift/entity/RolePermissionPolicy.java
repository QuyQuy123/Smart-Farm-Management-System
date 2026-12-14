package com.farmshift.backendFarmShift.entity;
import jakarta.persistence.*;
import lombok.Data;
@Entity @Table(name="role_permission_policies") @Data
public class RolePermissionPolicy {
    @Id @Column(length=40) private String role;
    @Version private Long version;
    @Column(nullable=false, columnDefinition="TEXT") private String permissionsJson;
    @Column(nullable=false) private String updatedBy;
    @Column(nullable=false) private java.time.Instant updatedAt;
}
