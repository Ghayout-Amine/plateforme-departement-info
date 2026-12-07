package ma.ump.deptinfo.backend.services.ai;

import java.util.List;

/**
 * PGDI2026-103 : réponse d'un appel au fournisseur IA (texte et/ou appels d'outils demandés).
 */
public record AiChatResult(
        String content,
        List<AiToolCall> toolCalls,
        String model
) {
    public boolean hasToolCalls() {
        return toolCalls != null && !toolCalls.isEmpty();
    }
}
