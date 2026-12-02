package ma.ump.deptinfo.backend.entities;

/**
 * PGDI2026-102 (US67) : étape du suivi d'une offre par l'étudiant (colonne application_trackings.status).
 * TO_REVIEW correspond au simple favori (« À voir ») ; les autres valeurs reprennent le MLD v02.
 */
public enum ApplicationStatus {
    TO_REVIEW,       // À voir : offre enregistrée en favori
    SENT,            // Postulé : candidature envoyée sur le site d'origine
    INTERVIEW,       // Entretien prévu ou passé
    OFFER_RECEIVED,  // Proposition reçue
    ACCEPTED,        // Proposition acceptée (stage obtenu)
    REJECTED,        // Candidature refusée
    WITHDRAWN;       // Abandonnée par l'étudiant

    /** Vrai dès que la candidature a été envoyée (toutes les étapes après « À voir »). */
    public boolean isApplied() {
        return this != TO_REVIEW;
    }
}
