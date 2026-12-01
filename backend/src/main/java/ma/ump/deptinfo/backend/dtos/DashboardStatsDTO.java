package ma.ump.deptinfo.backend.dtos;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * PGDI2026-102 : réponse de GET /api/dashboard/stats, adaptée au rôle de l'utilisateur connecté.
 * <ul>
 *   <li>kpis : les 4 à 5 cartes du haut du tableau de bord ;</li>
 *   <li>applicationsByStatus : suivi des offres (les siennes pour un étudiant, tout le département pour
 *       le chef / l'admin, vide pour un enseignant) ;</li>
 *   <li>internshipsByStatus : dossiers de stage (les siens pour un étudiant, tous pour le chef / l'admin) ;</li>
 *   <li>upcomingSteps : prochaines échéances de candidature (étudiant).</li>
 * </ul>
 */
public record DashboardStatsDTO(
        String role,
        List<DashboardKpiDTO> kpis,
        Map<String, Long> applicationsByStatus,
        Map<String, Long> internshipsByStatus,
        long studentsTrackingOffers,
        List<ApplicationTrackingResponseDTO> upcomingSteps,
        LocalDateTime generatedAt
) {
}
