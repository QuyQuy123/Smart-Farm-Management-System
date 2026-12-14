package com.farmshift.backendFarmShift.entity;
import jakarta.persistence.*;
import lombok.Data;
@Entity @Table(name="role_permission_audits") @Data
public class RolePermissionAudit {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false, length=40) private String role;
    @Column(nullable=false) private String changedBy;
    @Column(nullable=false) private java.time.Instant changedAt;
    @Column(nullable=false, columnDefinition="TEXT") private String beforeJson;
    @Column(nullable=false, columnDefinition="TEXT") private String afterJson;
}
