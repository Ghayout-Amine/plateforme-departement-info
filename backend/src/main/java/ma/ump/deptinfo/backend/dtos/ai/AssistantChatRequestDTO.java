package ma.ump.deptinfo.backend.dtos.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Assistant PGDI : question posée dans le widget, avec les derniers échanges pour garder le fil. */
public record AssistantChatRequestDTO(
        @NotBlank(message = "Le message est obligatoire")
        @Size(max = 1000, message = "Le message est limité à 1000 caractères") String message,
        @Valid @Size(max = 20, message = "Historique trop long") List<AssistantChatTurnDTO> history) {
}
