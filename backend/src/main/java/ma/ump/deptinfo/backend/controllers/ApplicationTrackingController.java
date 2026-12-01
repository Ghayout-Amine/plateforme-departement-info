package ma.ump.deptinfo.backend.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ma.ump.deptinfo.backend.dtos.ApplicationTrackingRequestDTO;
import ma.ump.deptinfo.backend.dtos.ApplicationTrackingResponseDTO;
import ma.ump.deptinfo.backend.dtos.ApplicationTrackingUpdateDTO;
import ma.ump.deptinfo.backend.entities.ApplicationStatus;
import ma.ump.deptinfo.backend.services.ApplicationTrackingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * PGDI2026-102 (US67) : favoris d'offres de stage et suivi des candidatures, pour l'étudiant connecté.
 * <pre>
 * GET    /api/stages/favoris[?status=SENT]   mes offres suivies (les plus récentes d'abord)
 * POST   /api/stages/favoris                 ajouter une offre (201) ; déjà enregistrée → 200 avec l'existante
 * PATCH  /api/stages/favoris/{id}            changer l'étape, la note ou la prochaine échéance
 * DELETE /api/stages/favoris/{id}            retirer l'offre
 * </pre>
 */
@RestController
@RequestMapping("/api/stages/favoris")
@PreAuthorize("hasRole('ETUDIANT')")
@Tag(name = "Offres de stage — favoris et candidatures", description = "PGDI2026-102 (US67)")
public class ApplicationTrackingController {

    private final ApplicationTrackingService trackingService;

    public ApplicationTrackingController(ApplicationTrackingService trackingService) {
        this.trackingService = trackingService;
    }

    @GetMapping
    @Operation(summary = "Mes offres suivies, filtrables par étape")
    public ResponseEntity<List<ApplicationTrackingResponseDTO>> getMine(
            @RequestParam(required = false) ApplicationStatus status, Authentication authentication) {
        return ResponseEntity.ok(trackingService.getMine(authentication.getName(), status));
    }

    @PostMapping
    @Operation(summary = "Enregistrer une offre en favori (ou une candidature trouvée ailleurs)")
    public ResponseEntity<ApplicationTrackingResponseDTO> add(
            @Valid @RequestBody ApplicationTrackingRequestDTO dto, Authentication authentication) {
        ApplicationTrackingService.AddResult result = trackingService.add(authentication.getName(), dto);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.tracking());
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Mettre à jour l'étape (À voir, Postulé, Entretien…), la note ou l'échéance")
    public ResponseEntity<ApplicationTrackingResponseDTO> update(
            @PathVariable Long id, @Valid @RequestBody ApplicationTrackingUpdateDTO dto, Authentication authentication) {
        return ResponseEntity.ok(trackingService.update(authentication.getName(), id, dto));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Retirer une offre suivie")
    public ResponseEntity<Void> delete(@PathVariable Long id, Authentication authentication) {
        trackingService.delete(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }
}
