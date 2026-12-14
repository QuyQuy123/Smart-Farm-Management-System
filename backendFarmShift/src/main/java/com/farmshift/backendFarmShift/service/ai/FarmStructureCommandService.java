package com.farmshift.backendFarmShift.service.ai;

import com.farmshift.backendFarmShift.dto.AiAssistantResponse;
import com.farmshift.backendFarmShift.entity.FarmArea;
import com.farmshift.backendFarmShift.repository.BarnRepository;
import com.farmshift.backendFarmShift.repository.FarmAreaRepository;
import com.farmshift.backendFarmShift.security.RoleNames;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves owner-only structure drafts. Never writes data; confirmation remains HMAC-protected. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FarmStructureCommandService {
    private final FarmAreaRepository areas;
    private final BarnRepository barns;
    private static final Pattern CREATE = Pattern.compile("\\b(?:tao|them|xay)\\s+(?:(?:moi|mot|1)\\s+)*(khu(?:\\s+(?:nuoi|vuc))?|chuong(?:\\s+nuoi)?|nha)(?=\\s|$)");
    private static final Pattern RAW_CREATE = Pattern.compile("(?iu)(?:tạo|tao|thêm|them|xây|xay)\\s+(?:(?:mới|moi|một|mot|1)\\s+)*(khu(?:\\s+(?:nuôi|nuoi|vực|vuc))?|chuồng(?:\\s+nuôi)?|chuong(?:\\s+nuoi)?|nhà|nha)\\s*(.*)");
    private static final Pattern STOP_NAME = Pattern.compile("(?iu)\\s+(?:thuộc|thuoc|trong|tại|tai|ở|o|khu|diện tích|dien tich|sức chứa|suc chua)\\b|[,;]");

    public static boolean isCreationCommand(String message) {
        String normalized = fold(message);
        Matcher match = CREATE.matcher(normalized);
        return match.find() && !("nha".equals(match.group(1))
                && normalized.substring(match.end()).stripLeading().startsWith("cung cap"));
    }

    public AiAssistantResponse handle(String message, String role, Map<String, Object> serverContext) {
        String normalized = fold(message);
        Matcher intent = CREATE.matcher(normalized);
        Map<String, Object> draft = new LinkedHashMap<>();
        boolean explicit = intent.find();
        if (explicit && "nha".equals(intent.group(1)) && normalized.substring(intent.end()).stripLeading().startsWith("cung cap")) return null;
        if (explicit) {
            draft.put("actionType", intent.group(1).startsWith("khu") ? "CREATE_AREA" : "CREATE_BARN");
        } else {
            if (serverContext == null || !"CLARIFICATION_REQUIRED".equals(serverContext.get("lastActionType"))
                    || !(serverContext.get("structureDraft") instanceof Map<?, ?> previous)
                    || !isFollowup(normalized)) return null;
            previous.forEach((key, value) -> { if (key instanceof String text && value != null) draft.put(text, value); });
        }
        if (!AiRbacPolicy.hasPermission("farm.manage", RoleNames.FARM_OWNER.equals(role))) return forbidden(role);
        String type = String.valueOf(draft.get("actionType"));
        Matcher raw = RAW_CREATE.matcher(Normalizer.normalize(message, Normalizer.Form.NFC));
        if (explicit && raw.find()) {
            String name = cleanName(raw.group(2));
            if ("CREATE_BARN".equals(type)) name = STOP_NAME.split(name, 2)[0].trim();
            if (usableName(name)) draft.put("name", prefixedName(name, type));
        } else if ("name".equals(draft.get("waitingFor"))) {
            String name = cleanName(message);
            if ("CREATE_BARN".equals(type)) name = STOP_NAME.split(name, 2)[0].trim();
            if (usableName(name)) draft.put("name", prefixedName(name, type));
        }
        if ("CREATE_BARN".equals(type)) {
            String areaText = null;
            Matcher area = Pattern.compile("(?iu)(?:thuộc|thuoc|trong|tại|tai|ở|o)\\s+((?:khu).*?)(?=\\s+(?:sức chứa|suc chua|diện tích|dien tich)|[,;]|$)").matcher(message);
            if (area.find()) areaText = area.group(1).trim();
            else if ("areaName".equals(draft.get("waitingFor")) && normalized.startsWith("khu ")) areaText = message.trim();
            if (areaText != null) draft.put("areaName", areaText);
            Matcher capacity = Pattern.compile("(?:suc chua|chua|toi da)\\s*[:=]?\\s*(-?\\d[\\d.,]*)").matcher(normalized);
            if (capacity.find()) draft.put("capacity", capacity.group(1));
            else if ("capacity".equals(draft.get("waitingFor")) && normalized.matches("\\d[\\d.]*\\s*(?:con)?")) draft.put("capacity", normalized.replaceAll("\\s*con$", ""));
            Matcher floor = Pattern.compile("(?:dien tich|dt|rong)\\s*[:=]?\\s*(-?\\d+(?:[.,]\\d+)?)").matcher(normalized);
            if (floor.find()) draft.put("floorArea", floor.group(1).replace(',', '.'));
        }
        return prepare(type, draft, role);
    }

    public AiAssistantResponse fromTool(String type, JsonNode tool, String role) {
        if (!AiRbacPolicy.hasPermission("farm.manage", RoleNames.FARM_OWNER.equals(role))) return forbidden(role);
        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("actionType", type);
        String name = tool.path("name").asText("").trim();
        if (usableName(name)) draft.put("name", prefixedName(name, type));
        if (tool.hasNonNull("area_name")) draft.put("areaName", tool.path("area_name").asText());
        if (tool.hasNonNull("capacity")) draft.put("capacity", tool.path("capacity").isNumber() ? tool.path("capacity").decimalValue() : tool.path("capacity").asText());
        if (tool.hasNonNull("area_m2")) draft.put("floorArea", tool.path("area_m2").asText());
        return prepare(type, draft, role);
    }

    private AiAssistantResponse prepare(String type, Map<String, Object> draft, String role) {
        if (!AiRbacPolicy.hasPermission("farm.manage", RoleNames.FARM_OWNER.equals(role))) return forbidden(role);
        if (!Set.of("CREATE_AREA", "CREATE_BARN").contains(type)) return null;
        if (!draft.containsKey("name")) return clarify(draft, "name", "CREATE_AREA".equals(type)
                ? "Bạn muốn đặt tên khu nuôi mới là gì? Ví dụ: Tạo khu mới tên Khu Gà Đẻ."
                : "Bạn muốn đặt tên nhà/chuồng mới là gì? Để tạo, cần tên chuồng, khu nuôi và sức chứa; diện tích là tùy chọn.", List.of());
        String name = String.valueOf(draft.get("name")).strip();
        if (name.length() > ("CREATE_AREA".equals(type) ? 150 : 100)) return invalid("Tên khu/chuồng vượt quá độ dài cho phép.");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("actionType", type);
        payload.put("name", name);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("CREATE_AREA".equals(type) ? "Tên khu nuôi" : "Tên chuồng", name);
        if ("CREATE_AREA".equals(type)) {
            if (areas.existsByNameKey(name.toLowerCase(Locale.ROOT))) return invalid("Khu nuôi " + name + " đã tồn tại. Vui lòng chọn tên khác.");
            details.put("Kho cám và kho thuốc", "Tự động tạo theo khu nuôi");
        } else {
            List<FarmArea> available = areas.findAll();
            String areaName = String.valueOf(draft.getOrDefault("areaName", ""));
            List<FarmArea> matches = available.stream().filter(a -> fold(a.getName()).equals(fold(areaName))).toList();
            if (matches.size() != 1) {
                List<Map<String, Object>> options = available.stream().limit(8).map(a -> Map.<String, Object>of("label", a.getName(), "prompt", a.getName(), "autoSend", true)).toList();
                return clarify(draft, "areaName", areaName.isBlank()
                        ? "Chuồng " + name + " thuộc khu nuôi nào? Hãy chọn hoặc nhập tên khu."
                        : "Không tìm thấy duy nhất khu nuôi " + areaName + ". Hãy chọn đúng khu có sẵn hoặc tạo khu trước.", options);
            }
            FarmArea area = matches.getFirst();
            if (barns.existsByAreaIdAndNameKey(area.getId(), name.toLowerCase(Locale.ROOT))) return invalid("Chuồng " + name + " đã tồn tại trong " + area.getName() + ".");
            if (!draft.containsKey("capacity")) return clarify(draft, "capacity", "Sức chứa tối đa của " + name + " là bao nhiêu con?", List.of());
            try {
                String capacityText = String.valueOf(draft.get("capacity"));
                if (draft.get("capacity") instanceof String && capacityText.matches("-?\\d{1,3}(?:\\.\\d{3})+")) capacityText = capacityText.replace(".", "");
                int capacity = new BigDecimal(capacityText.replace(',', '.')).intValueExact();
                if (capacity < 1 || capacity > 10_000_000) return invalid("Sức chứa phải là số nguyên từ 1 đến 10.000.000 con.");
                payload.put("capacity", capacity);
                details.put("Sức chứa", capacity + " con");
                if (draft.containsKey("floorArea")) {
                    BigDecimal floor = new BigDecimal(String.valueOf(draft.get("floorArea")));
                    if (floor.compareTo(new BigDecimal("0.01")) < 0 || floor.compareTo(new BigDecimal("1000000")) > 0) return invalid("Diện tích phải từ 0,01 đến 1.000.000 m².");
                    payload.put("floorArea", floor);
                    details.put("Diện tích", floor.stripTrailingZeros().toPlainString() + " m²");
                }
            } catch (NumberFormatException | ArithmeticException error) {
                return invalid("Sức chứa phải là số nguyên và diện tích phải là số hợp lệ.");
            }
            payload.put("areaId", area.getId());
            details.put("Khu nuôi", area.getName());
        }
        return AiAssistantResponse.builder().actionType(type).executed(false).requiresConfirmation(true)
                .reply("Vui lòng kiểm tra thông tin và xác nhận tạo " + name + ".")
                .actionContext(Map.of("structureDraft", Map.of()))
                .pendingAction(Map.of("actionType", type, "title", "Tạo " + name, "details", details, "payload", payload)).build();
    }

    private static AiAssistantResponse clarify(Map<String, Object> draft, String field, String reply, List<Map<String, Object>> options) {
        draft.put("waitingFor", field);
        return AiAssistantResponse.builder().actionType("CLARIFICATION_REQUIRED").executed(false).reply(reply)
                .clarificationOptions(options).actionContext(Map.of("structureDraft", new LinkedHashMap<>(draft))).build();
    }

    private static AiAssistantResponse invalid(String reply) {
        return AiAssistantResponse.builder().actionType("VALIDATION_ERROR").executed(false).reply(reply).build();
    }

    private static AiAssistantResponse forbidden(String role) {
        return RoleNames.ACCOUNTANT.equals(role) ? AiRbacPolicy.createAccountantForbiddenResponse() : AiRbacPolicy.createForbiddenResponse();
    }

    private static boolean isFollowup(String norm) {
        return !norm.contains("?") && !norm.matches(".*\\b(?:bao nhieu|the nao|con gi|dang nuoi)\\b.*")
                && norm.matches("(?:ten\\b.*|khu\\b.*|nha\\b.*|chuong\\b.*|thuoc\\b.*|suc chua\\b.*|dien tich\\b.*|\\d.*)");
    }

    private static String cleanName(String name) {
        return name.strip().replaceAll("(?iu)^(?:(?:mới|moi|tên|ten|là|la)(?:\\s+|$))+", "")
                .replaceAll("(?iu)\\s+(?:giúp tôi|giup toi|cho tôi|cho toi|nhé|nhe|với|voi|như thế nào|nhu the nao).*$", "")
                .replaceAll("^[\"“”']+|[\"“”'.!?]+$", "").strip();
    }

    private static boolean usableName(String name) {
        String normalized = fold(name);
        return !normalized.isBlank() && !Set.of("moi", "ten", "la", "nhu the nao", "the nao", "nuoi").contains(normalized)
                && !normalized.contains("nhu the nao") && !name.contains("?");
    }

    private static String prefixedName(String name, String type) {
        String normalized = fold(name);
        if ("CREATE_AREA".equals(type)) return normalized.startsWith("khu ") ? name : "Khu " + name;
        return normalized.startsWith("nha ") || normalized.startsWith("chuong ") ? name : "Nhà " + name.toUpperCase(Locale.ROOT);
    }

    private static String fold(String text) {
        return Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT).strip().replaceAll("\\s+", " ");
    }
}
