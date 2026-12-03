package ma.ump.deptinfo.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import ma.ump.deptinfo.backend.entities.AnnouncementMediaType;
import ma.ump.deptinfo.backend.entities.AnnouncementPriority;

import java.time.LocalDateTime;

/**
 * Corps de POST et PUT /api/actualites/departement (PGDI2026-89).
 * Exemple : { "title": "Soutenances PFE", "content": "Les soutenances auront lieu...", "priority": "IMPORTANTE", "pinned": true }
 * priority : NORMALE par défaut. publishedAt : maintenant si absent.
 *
 * PGDI2026-99 (médias) :
 * - mediaUrl + mediaType : lien http(s) vers une image, un GIF ou une vidéo (YouTube, MP4…) ;
 * - un fichier se dépose ensuite avec POST /api/actualites/departement/{id}/media ;
 * - removeMedia = true retire le média actuel (lien ou fichier).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnnouncementRequestDTO {

    @NotBlank(message = "Le titre est obligatoire")
    @Size(max = 200, message = "Le titre est limité à 200 caractères")
    private String title;

    @NotBlank(message = "Le contenu est obligatoire")
    @Size(max = 5000, message = "Le contenu est limité à 5000 caractères")
    private String content;

    private AnnouncementPriority priority;

    private boolean pinned;

    private LocalDateTime publishedAt;

    private AnnouncementMediaType mediaType;

    @Size(max = 1000, message = "Le lien du média est limité à 1000 caractères")
    private String mediaUrl;

    private boolean removeMedia;

    // Constructeur sans média (utilisé avant PGDI2026-99, gardé pour les tests existants)
    public AnnouncementRequestDTO(String title, String content, AnnouncementPriority priority,
                                  boolean pinned, LocalDateTime publishedAt) {
        this(title, content, priority, pinned, publishedAt, null, null, false);
    }
}
