package ma.ump.deptinfo.backend.dtos;

import jakarta.validation.constraints.Size;
import ma.ump.deptinfo.backend.entities.ApplicationStatus;

import java.time.LocalDate;

/**
 * PGDI2026-102 : mise à jour partielle du suivi (seuls les champs non nuls sont modifiés).
 * clearNextStep = true efface la prochaine échéance.
 */
public record ApplicationTrackingUpdateDTO(
        ApplicationStatus status,
        @Size(max = 2000) String notes,
        LocalDate nextStepAt,
        Boolean clearNextStep
) {
}
