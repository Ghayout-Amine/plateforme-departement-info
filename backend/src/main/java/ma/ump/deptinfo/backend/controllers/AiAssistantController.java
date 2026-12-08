package ma.ump.deptinfo.backend.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ma.ump.deptinfo.backend.dtos.ai.AssistantChatRequestDTO;
import ma.ump.deptinfo.backend.dtos.ai.AssistantChatResponseDTO;
import ma.ump.deptinfo.backend.dtos.ai.AssistantProfileDTO;
import ma.ump.deptinfo.backend.services.ai.assistant.AiAssistantService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Assistant PGDI (agent IA n°1) : chat du widget flottant.
 * Le rôle et l'utilisateur viennent du JWT ; les outils proposés au modèle dépendent du rôle.
 */
@RestController
@RequestMapping("/api/ai")
@Tag(name = "Assistant PGDI", description = "Chat IA avec accès aux données du portail selon le rôle (Tool Calling)")
public class AiAssistantController {

    private final AiAssistantService assistantService;

    public AiAssistantController(AiAssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @PostMapping("/chat")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Poser une question à l'assistant (notes, absences, emploi du temps, stages, offres, indicateurs…)")
    public ResponseEntity<AssistantChatResponseDTO> chat(@Valid @RequestBody AssistantChatRequestDTO request,
                                                         Authentication authentication) {
        return ResponseEntity.ok(assistantService.chat(authentication, request));
    }

    @GetMapping("/chat/profil")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Suggestions et données accessibles à l'assistant pour le rôle connecté")
    public ResponseEntity<AssistantProfileDTO> profile(Authentication authentication) {
        return ResponseEntity.ok(assistantService.profile(authentication));
    }
}
