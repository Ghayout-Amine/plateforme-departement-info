package ma.ump.deptinfo.backend.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ma.ump.deptinfo.backend.dtos.ModuleCoursResponseDTO;
import ma.ump.deptinfo.backend.dtos.ResourceResponseDTO;
import ma.ump.deptinfo.backend.dtos.ResourceUpdateDTO;
import ma.ump.deptinfo.backend.entities.ResourceType;
import ma.ump.deptinfo.backend.services.ResourceService;
import ma.ump.deptinfo.backend.services.ResourceStorageService;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/ressources")
@Tag(name = "Ressources pédagogiques", description = "Dépôt, visibilité et téléchargement par module")
public class ResourceController {
    private final ResourceService service;

    public ResourceController(ResourceService service) { this.service = service; }

    @GetMapping("/modules")
    @PreAuthorize("hasAnyRole('ADMIN','CHEF_DEPARTEMENT','ENSEIGNANT','ETUDIANT')")
    @Operation(summary = "Modules accessibles à l'utilisateur")
    public List<ModuleCoursResponseDTO> modules(Authentication authentication) {
        return service.getAvailableModules(authentication.getName());
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','CHEF_DEPARTEMENT','ENSEIGNANT','ETUDIANT')")
    @Operation(summary = "Lister les ressources visibles dans les modules accessibles")
    public List<ResourceResponseDTO> list(@RequestParam(required = false) Long moduleId,
            @RequestParam(required = false) ResourceType type, Authentication authentication) {
        return service.list(moduleId, type, authentication.getName());
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','CHEF_DEPARTEMENT','ENSEIGNANT')")
    @Operation(summary = "Déposer un fichier pédagogique ou publier un lien externe")
    public ResponseEntity<ResourceResponseDTO> create(
            @RequestParam String title,
            @RequestParam(required = false) String description,
            @RequestParam ResourceType type,
            @RequestParam Long moduleId,
            @RequestParam boolean published,
            @RequestParam(required = false) MultipartFile file,
            @RequestParam(required = false) String externalUrl,
            Authentication authentication) throws IOException {
        return ResponseEntity.status(201).body(service.create(title, description, type, moduleId,
                published, file, externalUrl, authentication.getName()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CHEF_DEPARTEMENT','ENSEIGNANT','ETUDIANT')")
    public ResourceResponseDTO getOne(@PathVariable Long id, Authentication authentication) {
        return service.getOne(id, authentication.getName());
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("hasAnyRole('ADMIN','CHEF_DEPARTEMENT','ENSEIGNANT','ETUDIANT')")
    @Operation(summary = "Télécharger un fichier pédagogique accessible")
    public ResponseEntity<ByteArrayResource> download(@PathVariable Long id, Authentication authentication) throws IOException {
        ResourceStorageService.StoredFile file = service.download(id, authentication.getName());
        byte[] bytes = service.readFile(file.key());
        MediaType type;
        try { type = MediaType.parseMediaType(file.mediaType()); }
        catch (RuntimeException ex) { type = MediaType.APPLICATION_OCTET_STREAM; }
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.originalName(), StandardCharsets.UTF_8).build().toString())
                .contentLength(bytes.length).body(new ByteArrayResource(bytes));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CHEF_DEPARTEMENT','ENSEIGNANT')")
    @Operation(summary = "Modifier les métadonnées et la visibilité d'une ressource")
    public ResourceResponseDTO update(@PathVariable Long id, @Valid @RequestBody ResourceUpdateDTO dto,
            Authentication authentication) {
        return service.update(id, dto, authentication.getName());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CHEF_DEPARTEMENT','ENSEIGNANT')")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une ressource pédagogique")
    public void delete(@PathVariable Long id, Authentication authentication) {
        service.delete(id, authentication.getName());
    }
}
