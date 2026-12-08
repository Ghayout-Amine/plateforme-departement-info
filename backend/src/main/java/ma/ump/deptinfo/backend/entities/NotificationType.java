package ma.ump.deptinfo.backend.entities;

/**
 * PGDI2026-106 : événement du portail à l'origine d'une notification in-app.
 */
public enum NotificationType {
    DEFENSE_PLANNED,
    DEFENSE_CANCELLED,
    AGREEMENT_VALIDATED,
    AGREEMENT_REJECTED,
    GRADE_PUBLISHED,
    ABSENCE_JUSTIFIED,
    URGENT_ANNOUNCEMENT
}
