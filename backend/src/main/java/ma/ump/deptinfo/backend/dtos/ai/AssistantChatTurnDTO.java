package ma.ump.deptinfo.backend.dtos.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Assistant PGDI : un message déjà échangé (historique renvoyé par le widget, sans données sensibles). */
public record AssistantChatTurnDTO(
        @NotBlank @Pattern(regexp = "user|assistant", message = "Le rôle doit être user ou assistant") String role,
        @NotBlank @Size(max = 4000) String content) {
}
