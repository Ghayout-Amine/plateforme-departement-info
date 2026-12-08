package ma.ump.deptinfo.backend.dtos.ai;

import java.util.List;

/** Assistant PGDI : ce que l'assistant sait faire pour le rôle connecté (suggestions et données accessibles). */
public record AssistantProfileDTO(String role, boolean configured, List<String> suggestions, List<String> capabilities) {
}
