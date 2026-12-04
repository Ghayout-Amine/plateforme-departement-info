package ma.ump.deptinfo.backend.entities;

/** Rôle d'un enseignant dans le jury (colonne defense_jury_members.jury_role). */
public enum JuryRole {
    PRESIDENT,
    EXAMINER,
    SUPERVISOR,   // L'encadrant académique : ajouté automatiquement au jury
    RAPPORTEUR
}
