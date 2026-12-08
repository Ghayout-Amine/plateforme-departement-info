package ma.ump.deptinfo.backend.services.ai.assistant;

import ma.ump.deptinfo.backend.entities.Role;
import ma.ump.deptinfo.backend.services.ai.AiToolDefinition;

import java.util.Map;
import java.util.Set;

/**
 * Assistant PGDI (agent IA n°1) : un outil que le modèle peut appeler.
 * L'outil lit les données avec l'e-mail du JWT ; le modèle ne choisit jamais l'utilisateur concerné.
 *
 * @param name        nom technique envoyé au modèle (snake_case)
 * @param label       libellé affiché dans le chat (« Relevé de notes »…)
 * @param description consigne donnée au modèle sur quand utiliser l'outil
 * @param parameters  schéma JSON des arguments (peut être vide)
 * @param roles       rôles autorisés à utiliser l'outil
 * @param executor    appel du vrai service métier, renvoie un texte compact
 */
public record AssistantTool(
        String name,
        String label,
        String description,
        Map<String, Object> parameters,
        Set<Role> roles,
        Executor executor
) {

    @FunctionalInterface
    public interface Executor {
        String run(Map<String, Object> arguments, String email);
    }

    public boolean allowedFor(Role role) {
        return role != null && roles.contains(role);
    }

    public AiToolDefinition definition() {
        return new AiToolDefinition(name, description, parameters);
    }
}
