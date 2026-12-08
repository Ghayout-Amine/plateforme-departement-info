package ma.ump.deptinfo.backend.dtos.ai;

import java.time.LocalDateTime;
import java.util.List;

/** PGDI2026-105 : résumé IA en français d'un article de veille (3 points clés). */
public record ArticleSummaryDTO(
        String link,
        List<String> keyPoints,
        String whyItMatters,
        String level,
        List<String> tags,
        String model,
        boolean cached,
        LocalDateTime generatedAt
) {
}
