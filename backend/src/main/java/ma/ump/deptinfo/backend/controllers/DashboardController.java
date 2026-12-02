package ma.ump.deptinfo.backend.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import ma.ump.deptinfo.backend.dtos.DashboardStatsDTO;
import ma.ump.deptinfo.backend.services.DashboardStatsService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * PGDI2026-102 (US60/US61) : GET /api/dashboard/stats — indicateurs KPI du tableau de bord selon le rôle
 * (chef / admin, enseignant, étudiant). Réservé aux utilisateurs connectés ; /api/stats reste public pour l'accueil.
 */
@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "Tableau de bord", description = "PGDI2026-102")
public class DashboardController {

    private final DashboardStatsService dashboardStatsService;

    public DashboardController(DashboardStatsService dashboardStatsService) {
        this.dashboardStatsService = dashboardStatsService;
    }

    @GetMapping("/stats")
    @Operation(summary = "KPI du tableau de bord pour l'utilisateur connecté")
    public ResponseEntity<DashboardStatsDTO> getStats(Authentication authentication) {
        return ResponseEntity.ok(dashboardStatsService.getStats(authentication.getName()));
    }
}
