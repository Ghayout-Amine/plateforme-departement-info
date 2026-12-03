package ma.ump.deptinfo.backend.dtos;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import ma.ump.deptinfo.backend.entities.AnnouncementMediaType;
import ma.ump.deptinfo.backend.entities.AnnouncementPriority;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnnouncementResponseDTO {

    private Long id;
    private String title;
    private String content;
    private AnnouncementPriority priority;
    private boolean pinned;
    private LocalDateTime publishedAt;
    private String authorName;
    private LocalDateTime updatedAt;

    // PGDI2026-99 : lien à afficher (fichier servi par /api/actualites/media/{fichier} ou lien externe)
    private AnnouncementMediaType mediaType;
    private String mediaUrl;
    // true si le média est un fichier déposé sur le serveur, false si c'est un lien externe
    private boolean mediaUploaded;
}
