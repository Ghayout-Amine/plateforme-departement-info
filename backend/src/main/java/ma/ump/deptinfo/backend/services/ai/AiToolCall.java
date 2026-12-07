package ma.ump.deptinfo.backend.services.ai;

import java.util.Map;

/**
 * PGDI2026-103 : demande d'exécution d'un outil renvoyée par le modèle IA.
 */
public record AiToolCall(
        String id,
        String name,
        String rawArguments,
        Map<String, Object> arguments
) {
}
