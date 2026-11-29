package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.dto.request.FarmAreaRequest;
import com.farmshift.backendFarmShift.repository.BarnRepository;
import com.farmshift.backendFarmShift.repository.FarmAreaRepository;
import com.farmshift.backendFarmShift.repository.WarehouseCategoryRepository;
import com.farmshift.backendFarmShift.service.FarmAreaService;
import com.farmshift.backendFarmShift.service.AiAssistantService;
import com.farmshift.backendFarmShift.service.ai.AiRbacPolicy;
import com.farmshift.backendFarmShift.service.ai.AiRateLimiter;
import com.farmshift.backendFarmShift.service.ai.FarmStructureCommandService;
import com.farmshift.backendFarmShift.service.ai.handler.StructuredLlmToolFallbackHandler;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"ai-service.llm-first-enabled=true", "ai-service.allow-client-auto-execute=false"})
@Transactional
@WithMockUser(username = "owner@farm.test", authorities = "ROLE_FARM_OWNER")
class AiFarmStructureIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired FarmAreaRepository areas;
    @Autowired BarnRepository barns;
    @Autowired WarehouseCategoryRepository warehouses;
    @Autowired FarmAreaService areaService;
    @Autowired FarmStructureCommandService commands;
    @Autowired StructuredLlmToolFallbackHandler tools;
    @Autowired AiRateLimiter rateLimiter;
    @Autowired AiAssistantService assistant;
    @Autowired com.farmshift.backendFarmShift.service.ai.DynamicVietnameseSpeechNormalizer normalizer;
    long areaId;

    @BeforeEach void setup() {
        rateLimiter.resetAll();
        areaId = areaService.create(new FarmAreaRequest("Khu C Thử", null, null, "")).id();
    }

    JsonNode ask(String text, String session) throws Exception {
        return mapper.readTree(mvc.perform(post("/api/ai/assistant").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("message", text, "sessionId", session, "autoExecute", true))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test void screenshotPhrasesAskForNamesAndDoNotCreatePlaceholderNames() throws Exception {
        long count = areas.count();
        for (String text : List.of("Tôi muốn tạo 1 khu mới", "Tôi đang muốn tạo 1 chuồng mới như thế nào", "Tôi muốn tạo một nhà mới")) {
            JsonNode result = ask(text, text);
            assertEquals("CLARIFICATION_REQUIRED", result.path("actionType").asText());
            assertFalse(result.path("executed").asBoolean());
            assertFalse(result.path("requiresConfirmation").asBoolean());
        }
        assertEquals(count, areas.count());
    }

    @Test void ownerCanCompleteAreaNameInNextTurnAndOnlyConfirmCreatesAreaAndWarehouses() throws Exception {
        long count = areas.count(), warehouseCount = warehouses.count();
        ask("Tôi muốn tạo 1 khu mới", "area-dialog");
        JsonNode card = ask("Khu Gà Đẻ", "area-dialog");
        assertEquals("CREATE_AREA", card.path("actionType").asText());
        assertTrue(card.path("requiresConfirmation").asBoolean());
        assertEquals(count, areas.count());
        JsonNode payload = card.path("pendingAction").path("payload");
        assertFalse(payload.path("actionToken").asText().isBlank());
        String confirmation = mapper.writeValueAsString(Map.of("sessionId", "area-dialog", "confirmAction", true, "pendingActionPayload", payload));
        mvc.perform(post("/api/ai/assistant").contentType(MediaType.APPLICATION_JSON).content(confirmation)).andExpect(status().isOk());
        assertEquals(count + 1, areas.count());
        assertEquals(warehouseCount + 2, warehouses.count());
        mvc.perform(post("/api/ai/assistant").contentType(MediaType.APPLICATION_JSON).content(confirmation)).andExpect(status().isForbidden());
    }

    @Test void barnNeedsExplicitAreaAndCapacityAndDoesNotInferEither() throws Exception {
        long count = barns.count();
        JsonNode missingArea = ask("Tạo nhà C1 diện tích 600m2", "barn-dialog");
        assertEquals("CLARIFICATION_REQUIRED", missingArea.path("actionType").asText());
        assertEquals("areaName", missingArea.path("actionContext").path("structureDraft").path("waitingFor").asText());
        assertFalse(missingArea.path("clarificationOptions").get(0).path("prompt").asText().isBlank());
        JsonNode missingCapacity = ask("Khu C Thử", "barn-dialog");
        assertEquals("capacity", missingCapacity.path("actionContext").path("structureDraft").path("waitingFor").asText());
        JsonNode card = ask("5.000 con", "barn-dialog");
        assertEquals("CREATE_BARN", card.path("actionType").asText());
        JsonNode payload = card.path("pendingAction").path("payload");
        assertEquals(areaId, payload.path("areaId").asLong());
        assertEquals(5000, payload.path("capacity").asInt());
        assertEquals(0, new BigDecimal("600").compareTo(payload.path("floorArea").decimalValue()));
        assertEquals(count, barns.count());
        mvc.perform(post("/api/ai/assistant").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("confirmAction", true, "pendingActionPayload", payload))))
                .andExpect(status().isOk());
        assertEquals(count + 1, barns.count());
        assertTrue(barns.existsByAreaIdAndNameKey(areaId, "nhà c1"));
    }

    @Test void accountantAndWorkerCannotCreateEvenUsingNaturalPhrasesOrOwnerCard() throws Exception {
        JsonNode card = ask("Tạo khu mới tên Khu Riêng", "owner-card");
        long count = areas.count();
        for (String role : List.of("ROLE_ACCOUNTANT", "ROLE_FARM_WORKER")) {
            for (String text : List.of("Tôi muốn tạo 1 khu mới", "Tạo nhà C9 thuộc Khu C Thử sức chứa 1000 con")) {
                JsonNode result = mapper.readTree(mvc.perform(post("/api/ai/assistant").with(user(role + "@farm.test").authorities(() -> role))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("message", text))))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
                assertEquals("RBAC_BLOCKED", result.path("actionType").asText());
                assertFalse(result.path("requiresConfirmation").asBoolean());
            }
            mvc.perform(post("/api/ai/assistant").with(user(role + "@farm.test").authorities(() -> role))
                    .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("confirmAction", true,
                            "pendingActionPayload", card.path("pendingAction").path("payload")))))
                    .andExpect(status().isForbidden());
        }
        assertEquals(count, areas.count());
    }

    @Test void structuredToolsAreOwnerOnlyAndRejectFractionalCapacityAndUnknownArea() throws Exception {
        for (boolean[] role : List.of(new boolean[]{false, false}, new boolean[]{true, false}, new boolean[]{false, true})) {
            JsonNode schema = mapper.valueToTree(tools.buildCoreLlmFirstToolSchemas(role[0], role[1]));
            boolean found = false;
            for (JsonNode tool : schema) if ("create_barn".equals(tool.path("function").path("name").asText())) found = true;
            assertEquals(!role[0] && !role[1], found);
        }
        JsonNode args = mapper.readTree("{\"name\":\"Nhà C8\",\"area_name\":\"Khu C Thử\",\"capacity\":1000.5}");
        assertEquals("VALIDATION_ERROR", commands.fromTool("CREATE_BARN", args, "ROLE_FARM_OWNER").getActionType());
        assertEquals("RBAC_BLOCKED", commands.fromTool("CREATE_BARN", args, "ROLE_ACCOUNTANT").getActionType());
        assertEquals("CLARIFICATION_REQUIRED", ask("Tạo nhà C8 thuộc Khu Không Có sức chứa 1000 con", "unknown-area").path("actionType").asText());
        assertFalse(AiRbacPolicy.isAllowedForRole("UNKNOWN", "CREATE_BARN"));
        assertFalse(AiRbacPolicy.isAllowedForRole(null, "CREATE_AREA"));
    }

    @Test void nativeCreateToolFromLlmAlsoProducesSignedCardWithoutWriting() throws Exception {
        var template = (org.springframework.web.client.RestTemplate) org.springframework.test.util.ReflectionTestUtils.getField(assistant, "restTemplate");
        var originalFactory = template.getRequestFactory();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(template).build();
        long count = barns.count();
        try {
            String response = mapper.writeValueAsString(Map.of("content", "", "provider", "test", "fallback", false,
                    "toolCalls", List.of(Map.of("id", "create-barn", "type", "function", "function", Map.of("name", "create_barn",
                            "arguments", mapper.writeValueAsString(Map.of("name", "Nhà C8", "area_name", "Khu C Thử", "capacity", 1500)))))));
            server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("http://localhost:8000/api/voice/chat"))
                    .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(response, MediaType.APPLICATION_JSON));
            JsonNode card = ask("Thiết lập thêm một dãy nuôi C8 giúp tôi", "native-tool");
            assertEquals("CREATE_BARN", card.path("actionType").asText());
            assertTrue(card.path("requiresConfirmation").asBoolean());
            assertEquals(1500, card.path("pendingAction").path("payload").path("capacity").asInt());
            assertEquals(count, barns.count());
            server.verify();
        } finally {
            template.setRequestFactory(originalFactory);
        }
    }

    @Test void tamperedCardAndDuplicateAreaDoNotWrite() throws Exception {
        JsonNode duplicate = ask("Tạo khu mới tên Khu C Thử", "duplicate");
        assertEquals("VALIDATION_ERROR", duplicate.path("actionType").asText());
        JsonNode card = ask("Tạo nhà C7 thuộc Khu C Thử sức chứa 1000 con", "tamper");
        var payload = (com.fasterxml.jackson.databind.node.ObjectNode) card.path("pendingAction").path("payload").deepCopy();
        payload.put("capacity", 2000);
        long count = barns.count();
        mvc.perform(post("/api/ai/assistant").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("confirmAction", true, "pendingActionPayload", payload))))
                .andExpect(status().isForbidden());
        assertEquals(count, barns.count());
    }

    @Test void voiceNormalizationPreservesNewStructureNamesInsteadOfAligningToExistingOnes() {
        String command = "Tạo nhà D1 thuộc Khu C Thử sức chứa 1000 con";
        var result = normalizer.normalizeWithCorrectionsScoped(command, Map.of("barns", List.of("Nhà A1")));
        assertTrue(result.normalizedText().contains("D1"));
        assertFalse(result.normalizedText().contains("A1"));
        assertTrue(result.corrections().isEmpty());
    }
}
