package ma.ump.deptinfo.backend.dtos.ai;

import java.time.LocalDateTime;
import java.util.List;

/** PGDI2026-105 : compatibilité profil / offre et message de candidature proposé. */
public record OfferAnalysisDTO(
        int score,
        String verdict,
        List<String> strengths,
        List<String> gaps,
        List<String> advice,
        String coverLetter,
        List<String> profileUsed,
        String model,
        boolean cached,
        LocalDateTime generatedAt
) {
}
