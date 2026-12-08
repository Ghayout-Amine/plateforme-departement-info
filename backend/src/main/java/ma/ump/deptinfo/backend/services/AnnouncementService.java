package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.AnnouncementRequestDTO;
import ma.ump.deptinfo.backend.dtos.AnnouncementResponseDTO;
import ma.ump.deptinfo.backend.entities.Announcement;
import ma.ump.deptinfo.backend.entities.AnnouncementPriority;
import ma.ump.deptinfo.backend.entities.User;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.AnnouncementRepository;
import ma.ump.deptinfo.backend.repositories.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

import java.time.LocalDateTime;
import java.util.List;

/**
 * PGDI2026-89 : annonces officielles du département.
 * Lecture publique ; publication, modification, épinglage et suppression par l'admin
 * ou le chef de département. Les annonces épinglées restent en tête du fil.
 * PGDI2026-99 : chaque annonce peut porter une image, un GIF ou une vidéo (fichier déposé ou lien http/https).
 */
@Service
@Transactional
public class AnnouncementService {

    private final AnnouncementRepository announcementRepository;
    private final UserRepository userRepository;
    private final AnnouncementMediaStorageService mediaStorage;
    private final NotificationService notificationService;

    public static final String MEDIA_PATH = "/api/actualites/media/";

    public AnnouncementService(AnnouncementRepository announcementRepository, UserRepository userRepository,
                               AnnouncementMediaStorageService mediaStorage,
                               NotificationService notificationService) {
        this.announcementRepository = announcementRepository;
        this.userRepository = userRepository;
        this.mediaStorage = mediaStorage;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<AnnouncementResponseDTO> getAll() {
        return announcementRepository.findAllByOrderByPinnedDescPublishedAtDesc().stream()
                .map(this::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public AnnouncementResponseDTO getById(Long id) {
        return toResponseDTO(findAnnouncement(id));
    }

    // L'auteur est l'utilisateur connecté (email tiré du token JWT)
    public AnnouncementResponseDTO create(AnnouncementRequestDTO dto, String authorEmail) {
        User author = userRepository.findByEmail(authorEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable : " + authorEmail));

        Announcement announcement = new Announcement();
        announcement.setAuthor(author);
        apply(announcement, dto);
        applyMedia(announcement, dto);
        if (announcement.getPublishedAt() == null) {
            announcement.setPublishedAt(LocalDateTime.now());
        }
        Announcement saved = announcementRepository.save(announcement);
        // PGDI2026-106 : une annonce urgente prévient tous les comptes actifs
        if (saved.getPriority() == AnnouncementPriority.URGENTE) {
            notificationService.urgentAnnouncement(saved);
        }
        return toResponseDTO(saved);
    }

    public AnnouncementResponseDTO update(Long id, AnnouncementRequestDTO dto) {
        Announcement announcement = findAnnouncement(id);
        LocalDateTime previousDate = announcement.getPublishedAt();
        AnnouncementPriority previousPriority = announcement.getPriority();
        apply(announcement, dto);
        applyMedia(announcement, dto);
        if (announcement.getPublishedAt() == null) {
            announcement.setPublishedAt(previousDate);
        }
        Announcement saved = announcementRepository.save(announcement);
        // Notifie seulement le passage à URGENTE (pas chaque modification d'une annonce déjà urgente)
        if (saved.getPriority() == AnnouncementPriority.URGENTE && previousPriority != AnnouncementPriority.URGENTE) {
            notificationService.urgentAnnouncement(saved);
        }
        return toResponseDTO(saved);
    }

    // Épingler / désépingler
    public AnnouncementResponseDTO togglePin(Long id) {
        Announcement announcement = findAnnouncement(id);
        announcement.setPinned(!announcement.isPinned());
        return toResponseDTO(announcementRepository.save(announcement));
    }

    public void delete(Long id) {
        Announcement announcement = findAnnouncement(id);
        String file = announcement.getMediaFile();
        announcementRepository.delete(announcement);
        mediaStorage.deleteQuietly(file);
    }

    // PGDI2026-99 : dépôt d'une image, d'un GIF ou d'une vidéo ; remplace le média précédent
    public AnnouncementResponseDTO uploadMedia(Long id, MultipartFile file) throws IOException {
        Announcement announcement = findAnnouncement(id);
        AnnouncementMediaStorageService.StoredMedia stored = mediaStorage.store(file);
        String previousFile = announcement.getMediaFile();
        announcement.setMediaType(stored.type());
        announcement.setMediaFile(stored.key());
        announcement.setMediaUrl(null);
        Announcement saved;
        try {
            saved = announcementRepository.save(announcement);
        } catch (RuntimeException ex) {
            mediaStorage.deleteQuietly(stored.key());
            throw ex;
        }
        mediaStorage.deleteQuietly(previousFile);
        return toResponseDTO(saved);
    }

    public AnnouncementResponseDTO removeMedia(Long id) {
        Announcement announcement = findAnnouncement(id);
        String previousFile = announcement.getMediaFile();
        announcement.clearMedia();
        Announcement saved = announcementRepository.save(announcement);
        mediaStorage.deleteQuietly(previousFile);
        return toResponseDTO(saved);
    }

    // ---------- méthodes utilitaires ----------

    private void apply(Announcement announcement, AnnouncementRequestDTO dto) {
        announcement.setTitle(dto.getTitle().trim());
        announcement.setContent(dto.getContent().trim());
        announcement.setPriority(dto.getPriority() != null ? dto.getPriority() : AnnouncementPriority.NORMALE);
        announcement.setPinned(dto.isPinned());
        announcement.setPublishedAt(dto.getPublishedAt());
    }

    /**
     * Règles média du formulaire :
     * - removeMedia : on retire le média (lien ou fichier) ;
     * - mediaUrl renseigné : le lien remplace le média actuel (le fichier éventuel est supprimé) ;
     * - mediaUrl vide : un fichier déjà déposé est conservé, un ancien lien est retiré.
     */
    private void applyMedia(Announcement announcement, AnnouncementRequestDTO dto) {
        String previousFile = announcement.getMediaFile();
        boolean hasUrl = dto.getMediaUrl() != null && !dto.getMediaUrl().isBlank();

        if (dto.isRemoveMedia()) {
            announcement.clearMedia();
        } else if (hasUrl) {
            if (dto.getMediaType() == null) {
                throw new BadRequestException("Précisez le type du média (IMAGE ou VIDEO).");
            }
            announcement.setMediaUrl(AnnouncementMediaStorageService.validateExternalUrl(dto.getMediaUrl()));
            announcement.setMediaType(dto.getMediaType());
            announcement.setMediaFile(null);
        } else if (previousFile == null) {
            announcement.clearMedia();
        }

        if (previousFile != null && !previousFile.equals(announcement.getMediaFile())) {
            mediaStorage.deleteQuietly(previousFile);
        }
    }

    private Announcement findAnnouncement(Long id) {
        return announcementRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Annonce introuvable avec l'id : " + id));
    }

    private AnnouncementResponseDTO toResponseDTO(Announcement a) {
        User author = a.getAuthor();
        String authorName = author == null ? null
                : (author.getFirstName() + " " + author.getLastName()).trim();
        return new AnnouncementResponseDTO(
                a.getId(),
                a.getTitle(),
                a.getContent(),
                a.getPriority(),
                a.isPinned(),
                a.getPublishedAt(),
                authorName,
                a.getUpdatedAt(),
                a.getMediaType(),
                a.getMediaFile() != null ? MEDIA_PATH + a.getMediaFile() : a.getMediaUrl(),
                a.getMediaFile() != null
        );
    }
}
