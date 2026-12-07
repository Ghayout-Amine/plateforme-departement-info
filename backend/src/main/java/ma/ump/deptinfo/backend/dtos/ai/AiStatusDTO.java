package ma.ump.deptinfo.backend.dtos.ai;

/** PGDI2026-105 : état du service IA pour adapter l'interface (boutons désactivés si non configuré). */
public record AiStatusDTO(boolean configured, String model, int maxRequests, int windowMinutes) {
}
