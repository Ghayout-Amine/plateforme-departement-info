package ma.ump.deptinfo.backend.dtos.ai;

import java.time.LocalDateTime;
import java.util.List;

/** PGDI2026-105 : encadrant et jury proposés pour un PFE, avec justification et contrôle des conflits. */
public record StaffingSuggestionDTO(
        Long internshipId,
        TeacherPick supervisor,
        boolean supervisorAlreadyAssigned,
        List<TeacherPick> jury,
        List<Unavailable> unavailable,
        boolean slotChecked,
        String summary,
        List<String> warnings,
        boolean aiGenerated,
        String model,
        LocalDateTime generatedAt
) {
    /** role : SUPERVISOR, PRESIDENT, EXAMINER ou RAPPORTEUR. */
    public record TeacherPick(Long teacherId, String name, String specialty, String role, String reason,
                              int supervisions, int matchScore) {
    }

    public record Unavailable(Long teacherId, String name, String reason) {
    }
}
