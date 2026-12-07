package ma.ump.deptinfo.backend.dtos.ai;

import java.time.LocalDateTime;

/** PGDI2026-105 : classement et brouillon de réponse proposés pour un message de contact. */
public record ContactReplySuggestionDTO(
        Long messageId,
        String category,
        String categoryLabel,
        String priority,
        String summary,
        String replySubject,
        String replyDraft,
        String model,
        boolean cached,
        LocalDateTime generatedAt
) {
}
