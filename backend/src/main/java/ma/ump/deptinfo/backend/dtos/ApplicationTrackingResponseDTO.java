package ma.ump.deptinfo.backend.dtos;

import ma.ump.deptinfo.backend.entities.ApplicationStatus;
import ma.ump.deptinfo.backend.entities.ApplicationTracking;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** PGDI2026-102 : offre suivie par l'étudiant, renvoyée par /api/stages/favoris. */
public record ApplicationTrackingResponseDTO(
        Long id,
        String title,
        String company,
        String location,
        String url,
        String source,
        String externalId,
        String snippet,
        LocalDate postedDate,
        ApplicationStatus status,
        LocalDate appliedAt,
        LocalDate nextStepAt,
        String notes,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static ApplicationTrackingResponseDTO from(ApplicationTracking t) {
        return new ApplicationTrackingResponseDTO(
                t.getId(), t.getPositionTitle(), t.getCompanyName(), t.getLocation(), t.getOfferUrl(),
                t.getSource(), t.getExternalId(), t.getSnippet(), t.getPostedDate(), t.getStatus(),
                t.getAppliedAt(), t.getNextStepAt(), t.getNotes(), t.getCreatedAt(), t.getUpdatedAt());
    }
}
