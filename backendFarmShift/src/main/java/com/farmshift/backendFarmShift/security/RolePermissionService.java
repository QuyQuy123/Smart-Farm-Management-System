package com.farmshift.backendFarmShift.security;

import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.Instant;
import java.util.*;

@Service("rolePermissions") @RequiredArgsConstructor
public class RolePermissionService {
    private final RolePermissionPolicyRepository repository;
    private final RolePermissionAuditRepository auditRepository;
    private final ObjectMapper mapper;
    public record RolePolicy(String role, long version, Map<String,Boolean> permissions, Map<String,Boolean> defaults, String updatedBy, Instant updatedAt) {}
    public record Update(long version, Map<String,Boolean> permissions) {}
    public record Configuration(List<PermissionCatalog.Permission> catalog, List<RolePolicy> roles) {}
    /** Internal scheduled jobs have no user; authenticated AI/tool calls use the same policy as HTTP. */
    public boolean any(Authentication auth, String... keys) { return java.util.Arrays.stream(keys).anyMatch(key -> allowed(auth,key)); }
    public Authentication currentAuthentication() { return org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication(); }
    public boolean internalAllowed(Authentication auth, String key) { return auth == null || allowed(auth, key); }
    public List<String> permissionAuthorities(List<String> roles) {
        Set<String> grants = new LinkedHashSet<>();
        for (String role : roles) {
            if (RoleNames.FARM_OWNER.equals(role)) { PermissionCatalog.all().forEach(p -> grants.add("PERM_" + p.key())); continue; }
            if (!RoleNames.ASSIGNABLE_EMPLOYEE_ROLES.contains(role)) continue;
            var values = authorizationPolicy(role).permissions();
            for (var definition : PermissionCatalog.all()) if (effective(definition.key(), values, new HashSet<>())) grants.add("PERM_" + definition.key());
        }
        return List.copyOf(grants);
    }
    public boolean allowed(Authentication auth, String key) {
        if (auth == null || !auth.isAuthenticated()) return false;
        PermissionCatalog.get(key);
        return auth.getAuthorities().stream().anyMatch(a -> allowedForRole(a.getAuthority(), key));
    }
    public boolean allowedForRole(String role, String key) {
        if (RoleNames.FARM_OWNER.equals(role)) return true;
        if (!RoleNames.ASSIGNABLE_EMPLOYEE_ROLES.contains(role)) return false;
        var values = authorizationPolicy(role).permissions();
        return effective(key, values, new HashSet<>());
    }
    private boolean effective(String key, Map<String,Boolean> values, Set<String> visiting) {
        if (!Boolean.TRUE.equals(values.get(key)) || !visiting.add(key)) return false;
        for (String dependency : PermissionCatalog.get(key).requires()) {
            if (!effective(dependency, values, new HashSet<>(visiting))) return false;
        }
        return true;
    }
    private RolePolicy authorizationPolicy(String role) {
        var request = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (request == null) return policy(role);
        String key = RolePermissionService.class.getName() + ":" + role;
        var cached = request.getAttribute(key, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
        if (cached instanceof RolePolicy found) return found;
        var loaded = policy(role);
        request.setAttribute(key, loaded, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
        return loaded;
    }
    @Transactional(readOnly=true)
    public RolePolicy policy(String role) {
        Map<String,Boolean> defaults = PermissionCatalog.defaults(role);
        var row = repository.findById(role).orElse(null);
        Map<String,Boolean> values = new LinkedHashMap<>(defaults);
        if (row != null) values.putAll(read(row.getPermissionsJson()));
        return new RolePolicy(role, row == null ? -1 : row.getVersion(), values, defaults,
                row == null ? null : row.getUpdatedBy(), row == null ? null : row.getUpdatedAt());
    }
    public Configuration configuration() {
        return new Configuration(PermissionCatalog.all(), List.of(policy(RoleNames.FARM_OWNER), policy(RoleNames.ACCOUNTANT), policy(RoleNames.FARM_WORKER)));
    }
    @Transactional
    public RolePolicy update(String role, Update request, Authentication auth) {
        if (auth == null || auth.getAuthorities().stream().noneMatch(a -> RoleNames.FARM_OWNER.equals(a.getAuthority()))) throw new AccessDeniedException("Chỉ Chủ trang trại được chỉnh quyền.");
        if (!RoleNames.ASSIGNABLE_EMPLOYEE_ROLES.contains(role)) throw new BadRequestException("Chỉ được chỉnh quyền Kế toán và Công nhân.");
        if (request == null || request.permissions() == null || !request.permissions().keySet().equals(PermissionCatalog.defaults(role).keySet()) || request.permissions().containsValue(null)) throw new BadRequestException("Danh sách quyền không hợp lệ. Vui lòng tải lại cấu hình.");
        var previous = policy(role);
        if (previous.version() != request.version()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cấu hình đã thay đổi. Vui lòng tải lại trước khi lưu.");
        for (var definition : PermissionCatalog.all()) {
            if (Boolean.TRUE.equals(request.permissions().get(definition.key()))) {
                for (String dependency : definition.requires()) if (!Boolean.TRUE.equals(request.permissions().get(dependency))) throw new BadRequestException("Cần bật quyền liên quan trước: " + PermissionCatalog.get(dependency).label());
            }
        }
        var row = repository.findById(role).orElseGet(RolePermissionPolicy::new);
        row.setRole(role); row.setPermissionsJson(write(request.permissions())); row.setUpdatedBy(auth.getName()); row.setUpdatedAt(Instant.now());
        repository.saveAndFlush(row);
        var audit = new RolePermissionAudit();
        audit.setRole(role); audit.setChangedBy(auth.getName()); audit.setChangedAt(row.getUpdatedAt());
        audit.setBeforeJson(write(previous.permissions())); audit.setAfterJson(write(request.permissions())); auditRepository.save(audit);
        return policy(role);
    }
    public List<RolePermissionAudit> history() { return auditRepository.findTop30ByOrderByChangedAtDescIdDesc(); }
    private Map<String,Boolean> read(String json) {
        try { return mapper.readValue(json, new TypeReference<LinkedHashMap<String,Boolean>>() {}); }
        catch (Exception e) { throw new IllegalStateException("Không đọc được cấu hình phân quyền", e); }
    }
    private String write(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (Exception e) { throw new IllegalStateException("Không lưu được cấu hình phân quyền", e); }
    }
}
