package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.security.*;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.PurchaseService;
import com.farmshift.backendFarmShift.service.ai.AiRbacPolicy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

@SpringBootTest(properties="spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
class RolePermissionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired RolePermissionService permissions;
    @Autowired RolePermissionAuditRepository audits;
    @Autowired PurchaseService purchases;
    private void save(String role, Map<String,Boolean> values) throws Exception {
        var policy = permissions.policy(role);
        mvc.perform(put("/api/role-permissions/" + role).with(user("owner").authorities(new SimpleGrantedAuthority(RoleNames.FARM_OWNER)))
            .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(new RolePermissionService.Update(policy.version(),values))))
            .andExpect(status().isOk());
    }
    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void defaultsAreUnchangedAndOwnerCannotBeEdited() throws Exception {
        mvc.perform(get("/api/role-permissions")).andExpect(status().isOk()).andExpect(jsonPath("$.data.roles.length()").value(3));
        assertTrue(permissions.policy(RoleNames.ACCOUNTANT).permissions().get("purchase.create"));
        assertFalse(permissions.policy(RoleNames.ACCOUNTANT).permissions().get("farm.manage"));
        assertTrue(permissions.policy(RoleNames.FARM_WORKER).permissions().get("journal.write"));
        assertFalse(permissions.policy(RoleNames.FARM_WORKER).permissions().get("inventory.finance"));
        mvc.perform(put("/api/role-permissions/ROLE_FARM_OWNER").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(new RolePermissionService.Update(-1,PermissionCatalog.defaults(RoleNames.FARM_OWNER)))))
            .andExpect(status().isBadRequest());
        assertEquals(0,audits.count());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ROLE_ACCOUNTANT", "ROLE_FARM_WORKER"})
    @WithMockUser(authorities="ROLE_FARM_OWNER")
    void iotReadGrantDoesNotRequireHiddenAccessOrGrantControl(String role) throws Exception {
        var values = new LinkedHashMap<>(PermissionCatalog.defaults(role));
        values.put("iot.view", true); values.put("farm.view", true);
        values.put("iot.access", false); values.put("iot.manage", false); values.put("iot.publish", false);
        save(role, values);
        assertTrue(permissions.allowedForRole(role, "iot.view"));
        assertFalse(permissions.allowedForRole(role, "iot.manage"));
        assertEquals(List.of("iot.view"), PermissionCatalog.get("iot.access").requires());
        var staff = user("staff").authorities(new SimpleGrantedAuthority(role));
        mvc.perform(get("/api/barns/999/iot-events/control-permission").with(staff)).andExpect(status().isForbidden());
        values.put("iot.view", false); save(role, values);
        assertFalse(permissions.policy(role).permissions().get("iot.view"));
        mvc.perform(get("/api/barns/999/iot-events").with(staff)).andExpect(status().isForbidden());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ROLE_ACCOUNTANT", "ROLE_FARM_WORKER"})
    @WithMockUser(authorities="ROLE_FARM_OWNER")
    void dashboardAndFarmReadPermissionsControlApiIndependently(String role) throws Exception {
        var values = new LinkedHashMap<>(PermissionCatalog.defaults(role));
        // A role can be granted only these reads without the hidden legacy access permission.
        values.replaceAll((key, value) -> false);
        values.put("dashboard.view", true);
        values.put("farm.view", true);
        save(role, values);
        var staff = user("staff").authorities(new SimpleGrantedAuthority(role));
        mvc.perform(get("/api/dashboard").with(staff)).andExpect(status().isOk());
        mvc.perform(get("/api/farm-areas").with(staff)).andExpect(status().isOk());
        mvc.perform(get("/api/barns").with(staff)).andExpect(status().isOk());
        mvc.perform(get("/api/cycles/history").with(staff)).andExpect(status().isOk());
        mvc.perform(post("/api/farm-areas").with(staff).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Denied\"}"))
            .andExpect(status().isForbidden());
        values.put("dashboard.view", false);
        save(role, values);
        mvc.perform(get("/api/dashboard").with(staff)).andExpect(status().isForbidden());
        mvc.perform(get("/api/farm-areas").with(staff)).andExpect(status().isOk());
        values.put("farm.view", false);
        save(role, values);
        mvc.perform(get("/api/farm-areas").with(staff)).andExpect(status().isForbidden());
        mvc.perform(get("/api/barns").with(staff)).andExpect(status().isForbidden());
        mvc.perform(get("/api/cycles/history").with(staff)).andExpect(status().isForbidden());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ROLE_ACCOUNTANT", "ROLE_FARM_WORKER"})
    @WithMockUser(authorities="ROLE_FARM_OWNER")
    void farmManageGrantsAreaAndBarnCrudWithoutLegacyAccess(String role) throws Exception {
        var values = new LinkedHashMap<>(PermissionCatalog.defaults(role));
        values.put("farm.view", true); values.put("farm.manage", true); values.put("farm.access", false);
        save(role, values);
        var staff = user("staff").authorities(new SimpleGrantedAuthority(role));
        var areaResult = mvc.perform(post("/api/farm-areas").with(staff).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Dynamic area\"}"))
            .andExpect(status().isCreated()).andReturn();
        long areaId = mapper.readTree(areaResult.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(put("/api/farm-areas/" + areaId).with(staff).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Renamed area\"}"))
            .andExpect(status().isOk());
        String barnJson = "{\"areaId\":" + areaId + ",\"name\":\"Dynamic barn\",\"capacity\":100}";
        var barnResult = mvc.perform(post("/api/barns").with(staff).contentType(MediaType.APPLICATION_JSON).content(barnJson))
            .andExpect(status().isCreated()).andReturn();
        long barnId = mapper.readTree(barnResult.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(put("/api/barns/" + barnId).with(staff).contentType(MediaType.APPLICATION_JSON).content(barnJson.replace("Dynamic barn", "Renamed barn")))
            .andExpect(status().isOk());
        mvc.perform(get("/api/farm-areas/" + areaId).with(staff)).andExpect(status().isOk());
        mvc.perform(get("/api/barns/" + barnId).with(staff)).andExpect(status().isOk());
        mvc.perform(get("/api/barns/" + barnId + "/cycles").with(staff)).andExpect(status().isOk());
        values.put("farm.manage", false); save(role, values);
        mvc.perform(put("/api/barns/" + barnId).with(staff).contentType(MediaType.APPLICATION_JSON).content(barnJson)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/barns/" + barnId).with(staff)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/farm-areas/" + areaId).with(staff)).andExpect(status().isForbidden());
        values.put("farm.manage", true); save(role, values);
        mvc.perform(delete("/api/barns/" + barnId).with(staff)).andExpect(status().isOk());
        mvc.perform(delete("/api/farm-areas/" + areaId).with(staff)).andExpect(status().isOk());
    }
    @Test @WithMockUser(authorities="ROLE_ACCOUNTANT")
    void onlyOwnerMayReadConfigurationOrModifyIt() throws Exception {
        mvc.perform(get("/api/role-permissions/me")).andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value(RoleNames.ACCOUNTANT));
        mvc.perform(get("/api/role-permissions")).andExpect(status().isForbidden());
        mvc.perform(get("/api/role-permissions/history")).andExpect(status().isForbidden());
        mvc.perform(put("/api/role-permissions/ROLE_ACCOUNTANT").contentType(MediaType.APPLICATION_JSON).content("{}")) .andExpect(status().isForbidden());
    }
    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void grantAndRevokeApplyToApiWithoutNewLoginAndAuditIsRecorded() throws Exception {
        var role = RoleNames.ACCOUNTANT;
        mvc.perform(post("/api/farm-areas").with(user("accountant").authorities(new SimpleGrantedAuthority(role))).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Permission test area\"}")) .andExpect(status().isForbidden());
        var values = new LinkedHashMap<>(permissions.policy(role).permissions()); values.put("farm.manage",true); values.put("farm.access",true);
        save(role,values);
        mvc.perform(post("/api/farm-areas").with(user("accountant").authorities(new SimpleGrantedAuthority(role))).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Permission test area\"}")) .andExpect(status().isCreated());
        values.put("purchase.pay",false); save(role,values);
        mvc.perform(post("/api/purchases/999/pay").with(user("accountant").authorities(new SimpleGrantedAuthority(role))).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":1000}")) .andExpect(status().isForbidden());
        assertEquals(2,audits.count());
        assertTrue(audits.findTop30ByOrderByChangedAtDescIdDesc().get(0).getBeforeJson().contains("purchase.pay"));
        save(role,PermissionCatalog.defaults(role));
        assertFalse(permissions.allowedForRole(role,"farm.manage"));
        assertTrue(permissions.allowedForRole(role,"purchase.pay"));
    }
    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void rejectsMissingUnknownNullAndDependentPermissions() throws Exception {
        var values = new LinkedHashMap<>(permissions.policy(RoleNames.ACCOUNTANT).permissions());
        values.put("purchase.view",false);
        mvc.perform(put("/api/role-permissions/ROLE_ACCOUNTANT").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(new RolePermissionService.Update(-1,values)))) .andExpect(status().isBadRequest());
        values = new LinkedHashMap<>(PermissionCatalog.defaults(RoleNames.ACCOUNTANT)); values.put("unknown",true);
        mvc.perform(put("/api/role-permissions/ROLE_ACCOUNTANT").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(new RolePermissionService.Update(-1,values)))) .andExpect(status().isBadRequest());
        values.remove("unknown"); values.put("purchase.view",null);
        mvc.perform(put("/api/role-permissions/ROLE_ACCOUNTANT").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(new RolePermissionService.Update(-1,values)))) .andExpect(status().isBadRequest());
        assertEquals(0,audits.count());
    }
    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void staleRevisionCannotOverwriteSavedPolicy() throws Exception {
        var values=PermissionCatalog.defaults(RoleNames.ACCOUNTANT);
        save(RoleNames.ACCOUNTANT,values);
        mvc.perform(put("/api/role-permissions/ROLE_ACCOUNTANT").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(new RolePermissionService.Update(-1,values)))) .andExpect(status().isConflict());
        assertEquals(1,audits.count());
    }
    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void revokedPermissionAlsoBlocksDirectAiToolServiceCalls() throws Exception {
        var values = new LinkedHashMap<>(PermissionCatalog.defaults(RoleNames.ACCOUNTANT)); values.put("purchase.pay",false);
        save(RoleNames.ACCOUNTANT,values);
        var authorities = new ArrayList<SimpleGrantedAuthority>();
        authorities.add(new SimpleGrantedAuthority(RoleNames.ACCOUNTANT)); authorities.add(new SimpleGrantedAuthority("PERMISSIONS_LOADED"));
        permissions.permissionAuthorities(List.of(RoleNames.ACCOUNTANT)).forEach(key -> authorities.add(new SimpleGrantedAuthority(key)));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("accountant",null,authorities));
        assertFalse(AiRbacPolicy.isAllowedForRole(RoleNames.ACCOUNTANT,"PAY_PURCHASE_INVOICE"));
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> purchases.pay(999L,null));
    }
    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void grantedWorkerPermissionIsVisibleToAiPolicyWithoutChangingWorkerIdentity() throws Exception {
        var values = new LinkedHashMap<>(PermissionCatalog.defaults(RoleNames.FARM_WORKER));
        values.put("inventory.finance",true); save(RoleNames.FARM_WORKER,values);
        var auths = new ArrayList<SimpleGrantedAuthority>(); auths.add(new SimpleGrantedAuthority(RoleNames.FARM_WORKER)); auths.add(new SimpleGrantedAuthority("PERMISSIONS_LOADED"));
        permissions.permissionAuthorities(List.of(RoleNames.FARM_WORKER)).forEach(key -> auths.add(new SimpleGrantedAuthority(key)));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("worker",null,auths));
        assertTrue(AiRbacPolicy.hasPermission("inventory.finance",false));
        assertFalse(AiRbacPolicy.hasPermission("purchase.pay",true));
        assertTrue(auths.stream().anyMatch(a -> a.getAuthority().equals(RoleNames.FARM_WORKER)));
    }
    @Autowired com.farmshift.backendFarmShift.service.ai.handler.StructuredLlmToolFallbackHandler toolSchemas;
    @Test @WithMockUser(authorities="ROLE_FARM_OWNER")
    void llmToolCatalogFollowsGrantedAndRevokedPermissionsRatherThanRoleNames() throws Exception {
        var values = new LinkedHashMap<>(PermissionCatalog.defaults(RoleNames.ACCOUNTANT));
        values.put("farm.manage",true); values.put("farm.access",true);
        values.put("journal.access",true); values.put("journal.write",true);
        values.put("purchase.pay",false);
        save(RoleNames.ACCOUNTANT,values);
        var auths = new ArrayList<SimpleGrantedAuthority>(); auths.add(new SimpleGrantedAuthority(RoleNames.ACCOUNTANT)); auths.add(new SimpleGrantedAuthority("PERMISSIONS_LOADED"));
        permissions.permissionAuthorities(List.of(RoleNames.ACCOUNTANT)).forEach(key -> auths.add(new SimpleGrantedAuthority(key)));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("accountant",null,auths));
        var core = toolSchemas.buildCoreLlmFirstToolSchemas(false,true).stream().map(tool -> ((Map<?,?>)tool.get("function")).get("name")).toList();
        assertTrue(core.contains("create_barn")); assertTrue(core.contains("log_feed_consumption"));
        var fallback = toolSchemas.buildToolSchemas(false,true).stream().map(tool -> ((Map<?,?>)tool.get("function")).get("name")).toList();
        assertTrue(fallback.contains("log_feed")); assertFalse(fallback.contains("pay_purchase_invoice"));
    }

}
