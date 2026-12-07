package ma.ump.deptinfo.backend.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ma.ump.deptinfo.backend.dtos.ai.AiStatusDTO;
import ma.ump.deptinfo.backend.dtos.ai.ArticleSummaryDTO;
import ma.ump.deptinfo.backend.dtos.ai.ArticleSummaryRequestDTO;
import ma.ump.deptinfo.backend.dtos.ai.ContactReplySuggestionDTO;
import ma.ump.deptinfo.backend.dtos.ai.OfferAnalysisDTO;
import ma.ump.deptinfo.backend.dtos.ai.OfferAnalysisRequestDTO;
import ma.ump.deptinfo.backend.dtos.ai.StaffingRequestDTO;
import ma.ump.deptinfo.backend.dtos.ai.StaffingSuggestionDTO;
import ma.ump.deptinfo.backend.services.ai.AiAdvisorService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * PGDI2026-105 : Agent IA n°2 — actions décisionnelles en un clic (veille, contact, offres, PFE).
 * Chaque route est réservée au rôle qui voit le bouton correspondant ; l'utilisateur vient du JWT.
 */
@RestController
@RequestMapping("/api/ai/advisor")
@Tag(name = "Agent IA décisionnel", description = "Résumés de veille, réponses aux messages, compatibilité des offres, encadrement PFE")
public class AiAdvisorController {

    private final AiAdvisorService advisorService;

    public AiAdvisorController(AiAdvisorService advisorService) {
        this.advisorService = advisorService;
    }

    @GetMapping("/status")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "État du service IA (configuré, modèle, quota par utilisateur)")
    public ResponseEntity<AiStatusDTO> status() {
        return ResponseEntity.ok(advisorService.status());
    }

    @PostMapping("/veille/resume")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Résumer en français un article de veille (3 points clés)")
    public ResponseEntity<ArticleSummaryDTO> summarize(@Valid @RequestBody ArticleSummaryRequestDTO request,
                                                       Authentication authentication) {
        return ResponseEntity.ok(advisorService.summarizeArticle(authentication.getName(), request));
    }

    @PostMapping("/contact/{id}/suggestion")
    @PreAuthorize("hasAnyRole('ADMIN', 'CHEF_DEPARTEMENT')")
    @Operation(summary = "Classer un message de contact et proposer un brouillon de réponse")
    public ResponseEntity<ContactReplySuggestionDTO> suggestReply(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(advisorService.suggestContactReply(authentication.getName(), id));
    }

    @PostMapping("/offres/compatibilite")
    @PreAuthorize("hasRole('ETUDIANT')")
    @Operation(summary = "Analyser la compatibilité d'une offre avec le profil de l'étudiant et proposer un message de candidature")
    public ResponseEntity<OfferAnalysisDTO> analyzeOffer(@Valid @RequestBody OfferAnalysisRequestDTO request,
                                                         Authentication authentication) {
        return ResponseEntity.ok(advisorService.analyzeOffer(authentication.getName(), request));
    }

    @PostMapping("/stages/{id}/encadrement")
    @PreAuthorize("hasAnyRole('ADMIN', 'CHEF_DEPARTEMENT')")
    @Operation(summary = "Suggérer encadrant et jury de soutenance (spécialités, charge, créneau sans conflit)")
    public ResponseEntity<StaffingSuggestionDTO> suggestStaffing(@PathVariable Long id,
                                                                 @RequestBody(required = false) StaffingRequestDTO request,
                                                                 Authentication authentication) {
        return ResponseEntity.ok(advisorService.suggestStaffing(authentication.getName(), id, request));
    }
}
