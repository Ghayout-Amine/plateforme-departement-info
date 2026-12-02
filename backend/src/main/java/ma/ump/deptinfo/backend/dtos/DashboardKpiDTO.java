package ma.ump.deptinfo.backend.dtos;

/**
 * PGDI2026-102 (US60/US61) : une carte KPI du tableau de bord, calculée côté serveur.
 * tone = couleur de la carte (blue, teal, green, amber, red, violet) ; route = page ouverte au clic.
 */
public record DashboardKpiDTO(String key, String label, String value, String sub, String tone, String route) {
}
