package ma.ump.deptinfo.backend.entities;

/** Statut d'une soutenance (colonne defenses.status). */
public enum DefenseStatus {
    PLANNED,    // Soutenance planifiée
    DONE,       // Soutenue : la note finale est saisie
    POSTPONED,  // Reportée
    CANCELLED   // Annulée
}
