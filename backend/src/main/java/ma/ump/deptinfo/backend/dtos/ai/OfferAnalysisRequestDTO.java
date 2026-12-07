package ma.ump.deptinfo.backend.dtos.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** PGDI2026-105 : offre externe à comparer au profil de l'étudiant connecté. */
public record OfferAnalysisRequestDTO(
        @NotBlank(message = "L'intitulé de l'offre est obligatoire") @Size(max = 300) String title,
        @Size(max = 200) String company,
        @Size(max = 150) String location,
        @Size(max = 4000) String snippet,
        @Size(max = 700) String url,
        @Size(max = 30) String source
) {
}
