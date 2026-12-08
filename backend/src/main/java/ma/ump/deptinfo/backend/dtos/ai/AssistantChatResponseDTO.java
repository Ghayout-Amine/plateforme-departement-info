package ma.ump.deptinfo.backend.dtos.ai;

import java.util.List;

/**
 * Assistant PGDI : réponse affichée dans le widget.
 * toolsUsed : libellés des données consultées (« Relevé de notes »…), affichés sous la réponse.
 */
public record AssistantChatResponseDTO(String reply, List<String> toolsUsed, String model) {
}
