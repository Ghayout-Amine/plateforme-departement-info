package ma.ump.deptinfo.backend.services.ai;

import java.util.Map;

/**
 * PGDI2026-103 : définition d'un outil appelable par l'agent conversationnel (Tool Calling).
 */
public record AiToolDefinition(
        String name,
        String description,
        Map<String, Object> parameters
) {
    public Map<String, Object> toPayload() {
        Map<String, Object> schema = parameters == null || parameters.isEmpty()
                ? Map.of("type", "object", "properties", Map.of())
                : parameters;
        return Map.of(
                "type", "function",
                "function", Map.of(
                        "name", name,
                        "description", description,
                        "parameters", schema));
    }
}
