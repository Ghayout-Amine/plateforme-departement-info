package ma.ump.deptinfo.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.ump.deptinfo.backend.entities.ApplicationStatus;

/**
 * PGDI2026-102 : ajout d'une offre aux favoris (copie de l'offre externe affichée)
 * ou saisie d'une candidature trouvée ailleurs (sans lien).
 */
public record ApplicationTrackingRequestDTO(
        @NotBlank(message = "L'intitulé du poste est obligatoire") @Size(max = 255) String title,
        @Size(max = 200) String company,
        @Size(max = 150) String location,
        @Size(max = 700) String url,
        @Size(max = 30) String source,
        @Size(max = 150) String externalId,
        @Size(max = 1000) String snippet,
        String postedDate,          // AAAA-MM-JJ ou vide, comme JobOfferDto
        ApplicationStatus status,   // TO_REVIEW par défaut
        @Size(max = 2000) String notes
) {
}
