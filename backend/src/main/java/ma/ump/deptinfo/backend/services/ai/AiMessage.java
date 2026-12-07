package ma.ump.deptinfo.backend.services.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PGDI2026-103 : message d'une conversation IA au format OpenAI-compatible (Groq / Ollama / OpenAI).
 */
public record AiMessage(
        String role,
        String content,
        String toolCallId,
        List<AiToolCall> toolCalls
) {
    public static AiMessage system(String content) {
        return new AiMessage("system", content, null, List.of());
    }

    public static AiMessage user(String content) {
        return new AiMessage("user", content, null, List.of());
    }

    public static AiMessage assistant(String content) {
        return new AiMessage("assistant", content, null, List.of());
    }

    public static AiMessage assistantToolCalls(List<AiToolCall> toolCalls) {
        return new AiMessage("assistant", null, null, toolCalls == null ? List.of() : List.copyOf(toolCalls));
    }

    public static AiMessage toolResult(String toolCallId, String content) {
        return new AiMessage("tool", content, toolCallId, List.of());
    }

    /** Sérialise le message pour le corps JSON OpenAI / Groq. */
    public Map<String, Object> toPayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("role", role);
        if (content != null) {
            payload.put("content", content);
        }
        if (toolCallId != null && !toolCallId.isBlank()) {
            payload.put("tool_call_id", toolCallId);
        }
        if (toolCalls != null && !toolCalls.isEmpty()) {
            payload.put("tool_calls", toolCalls.stream()
                    .map(tc -> Map.<String, Object>of(
                            "id", tc.id(),
                            "type", "function",
                            "function", Map.of(
                                    "name", tc.name(),
                                    "arguments", tc.rawArguments() == null ? "{}" : tc.rawArguments())))
                    .toList());
        }
        return payload;
    }
}
