package ma.ump.deptinfo.backend.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ma.ump.deptinfo.backend.dtos.DefenseRequestDTO;
import ma.ump.deptinfo.backend.dtos.DefenseResponseDTO;
import ma.ump.deptinfo.backend.dtos.DefenseResultDTO;
import ma.ump.deptinfo.backend.services.DefenseService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * API des soutenances de PFE (PGDI2026-100, US58/US59).
 * ADMIN et CHEF_DEPARTEMENT planifient et notent ; étudiant, encadrant et jury consultent.
 */
@RestController
@RequestMapping("/api/internships/{id}/defense")
@Tag(name = "Soutenances PFE", description = "Planification de la soutenance, jury, note finale et consultation (US58/US59)")
public class DefenseController {

    private final DefenseService defenseService;

    public DefenseController(DefenseService defenseService) {
        this.defenseService = defenseService;
    }

    // PUT /api/internships/{id}/defense
    @PutMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'CHEF_DEPARTEMENT')")
    @Operation(summary = "Planifier ou replanifier la soutenance d'un PFE en cours (date, heure, salle ou lien, jury)")
    public ResponseEntity<DefenseResponseDTO> schedule(@PathVariable Long id,
                                                       @Valid @RequestBody DefenseRequestDTO dto) {
        return ResponseEntity.ok(defenseService.schedule(id, dto));
    }

    // PUT /api/internships/{id}/defense/result
    @PutMapping("/result")
    @PreAuthorize("hasAnyRole('ADMIN', 'CHEF_DEPARTEMENT')")
    @Operation(summary = "Saisir la note finale /20 : la soutenance est soutenue et le PFE terminé")
    public ResponseEntity<DefenseResponseDTO> recordResult(@PathVariable Long id,
                                                           @Valid @RequestBody DefenseResultDTO dto) {
        return ResponseEntity.ok(defenseService.recordResult(id, dto));
    }

    // DELETE /api/internships/{id}/defense
    @DeleteMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'CHEF_DEPARTEMENT')")
    @Operation(summary = "Annuler la soutenance planifiée")
    public ResponseEntity<DefenseResponseDTO> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(defenseService.cancel(id));
    }

    // GET /api/internships/{id}/defense
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'CHEF_DEPARTEMENT', 'ETUDIANT', 'ENSEIGNANT')")
    @Operation(summary = "Consulter la soutenance (département, étudiant, encadrant ou jury)")
    public ResponseEntity<DefenseResponseDTO> get(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(defenseService.getDefense(id, authentication.getName()));
    }
}
