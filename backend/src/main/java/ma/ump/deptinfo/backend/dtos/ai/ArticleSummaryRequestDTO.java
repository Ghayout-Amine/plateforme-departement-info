package ma.ump.deptinfo.backend.dtos.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** PGDI2026-105 : article de veille à résumer (le serveur préfère sa propre copie en cache si le lien la retrouve). */
public record ArticleSummaryRequestDTO(
        @NotBlank(message = "Le lien de l'article est obligatoire") @Size(max = 700) String link,
        @NotBlank(message = "Le titre de l'article est obligatoire") @Size(max = 400) String title,
        @Size(max = 4000) String summary,
        @Size(max = 80) String source
) {
}
