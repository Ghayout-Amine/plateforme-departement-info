package ma.ump.deptinfo.backend.dtos.ai;

import java.time.LocalDate;
import java.time.LocalTime;

/** PGDI2026-105 : créneau de soutenance envisagé (facultatif) pour vérifier les disponibilités du jury. */
public record StaffingRequestDTO(
        LocalDate defenseDate,
        LocalTime startTime,
        LocalTime endTime
) {
    public boolean hasSlot() {
        return defenseDate != null && startTime != null && endTime != null && endTime.isAfter(startTime);
    }
}
