package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.AnnouncementRequestDTO;
import ma.ump.deptinfo.backend.dtos.AnnouncementResponseDTO;
import ma.ump.deptinfo.backend.entities.Announcement;
import ma.ump.deptinfo.backend.entities.AnnouncementMediaType;
import ma.ump.deptinfo.backend.entities.AnnouncementPriority;
import ma.ump.deptinfo.backend.entities.User;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.AnnouncementRepository;
import ma.ump.deptinfo.backend.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AnnouncementServiceTest {

    @Mock
    private AnnouncementRepository announcementRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AnnouncementMediaStorageService mediaStorage;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private AnnouncementService announcementService;

    private User chef;

    @BeforeEach
    void setUp() {
        chef = new User();
        chef.setEmail("chef@pgdi.test");
        chef.setFirstName("Karim");
        chef.setLastName("Alaoui");
    }

    private Announcement announcement(Long id, String title, boolean pinned) {
        Announcement a = new Announcement();
        ReflectionTestUtils.setField(a, "id", id);
        a.setTitle(title);
        a.setContent("Contenu de l'annonce");
        a.setPinned(pinned);
        a.setPublishedAt(LocalDateTime.of(2026, 11, 20, 9, 0));
        a.setAuthor(chef);
        return a;
    }

    @Test
    @DisplayName("create - Succès : auteur connecté, priorité NORMALE et date du jour par défaut")
    void create_DefaultsAndAuthor() {
        when(userRepository.findByEmail("chef@pgdi.test")).thenReturn(Optional.of(chef));
        when(announcementRepository.save(any(Announcement.class))).thenAnswer(invocation -> {
            Announcement saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 1L);
            return saved;
        });
        AnnouncementRequestDTO dto = new AnnouncementRequestDTO("  Soutenances PFE  ", "Les soutenances auront lieu du 15 au 19 juin.", null, true, null);

        AnnouncementResponseDTO response = announcementService.create(dto, "chef@pgdi.test");

        assertEquals(1L, response.getId());
        assertEquals("Soutenances PFE", response.getTitle());
        assertEquals(AnnouncementPriority.NORMALE, response.getPriority());
        assertTrue(response.isPinned());
        assertNotNull(response.getPublishedAt());
        assertEquals("Karim Alaoui", response.getAuthorName());
        // Priorité NORMALE : aucune notification
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("create - Une annonce URGENTE notifie tous les comptes actifs")
    void create_UrgentNotifies() {
        when(userRepository.findByEmail("chef@pgdi.test")).thenReturn(Optional.of(chef));
        when(announcementRepository.save(any(Announcement.class))).thenAnswer(invocation -> invocation.getArgument(0));
        AnnouncementRequestDTO dto = new AnnouncementRequestDTO("Examens reportés", "Les examens sont reportés.", AnnouncementPriority.URGENTE, false, null);

        announcementService.create(dto, "chef@pgdi.test");

        verify(notificationService).urgentAnnouncement(any(Announcement.class));
    }

    @Test
    @DisplayName("update - Le passage à URGENTE notifie, la modification d'une annonce déjà urgente non")
    void update_NotifiesOnlyOnSwitchToUrgent() {
        Announcement normal = announcement(7L, "Info", false);
        when(announcementRepository.findById(7L)).thenReturn(Optional.of(normal));
        when(announcementRepository.save(any(Announcement.class))).thenAnswer(invocation -> invocation.getArgument(0));

        announcementService.update(7L, new AnnouncementRequestDTO("Info", "Contenu", AnnouncementPriority.URGENTE, false, null));
        verify(notificationService, times(1)).urgentAnnouncement(normal);

        // déjà urgente : une nouvelle modification ne renotifie pas
        announcementService.update(7L, new AnnouncementRequestDTO("Info v2", "Contenu", AnnouncementPriority.URGENTE, false, null));
        verify(notificationService, times(1)).urgentAnnouncement(any(Announcement.class));
    }

    @Test
    @DisplayName("create - Échec 404 : auteur introuvable")
    void create_UnknownAuthor() {
        when(userRepository.findByEmail("inconnu@pgdi.test")).thenReturn(Optional.empty());
        AnnouncementRequestDTO dto = new AnnouncementRequestDTO("Titre", "Contenu", AnnouncementPriority.URGENTE, false, null);

        assertThrows(ResourceNotFoundException.class, () -> announcementService.create(dto, "inconnu@pgdi.test"));
        verify(announcementRepository, never()).save(any());
    }

    @Test
    @DisplayName("getAll - L'ordre du repository (épinglées d'abord) est conservé")
    void getAll_PinnedFirst() {
        when(announcementRepository.findAllByOrderByPinnedDescPublishedAtDesc())
                .thenReturn(List.of(announcement(2L, "Épinglée", true), announcement(1L, "Normale", false)));

        List<AnnouncementResponseDTO> result = announcementService.getAll();

        assertEquals(2, result.size());
        assertTrue(result.get(0).isPinned());
        assertEquals("Épinglée", result.get(0).getTitle());
    }

    @Test
    @DisplayName("togglePin - Une annonce non épinglée devient épinglée")
    void togglePin_PinsAnnouncement() {
        Announcement existing = announcement(5L, "Examens", false);
        when(announcementRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(announcementRepository.save(existing)).thenReturn(existing);

        AnnouncementResponseDTO response = announcementService.togglePin(5L);

        assertTrue(response.isPinned());
    }

    @Test
    @DisplayName("update - Sans date fournie, la date de publication d'origine est conservée")
    void update_KeepsPublishedDate() {
        Announcement existing = announcement(5L, "Examens", false);
        when(announcementRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(announcementRepository.save(existing)).thenReturn(existing);
        AnnouncementRequestDTO dto = new AnnouncementRequestDTO("Examens (nouvelle salle)", "Amphi B", AnnouncementPriority.IMPORTANTE, false, null);

        AnnouncementResponseDTO response = announcementService.update(5L, dto);

        assertEquals("Examens (nouvelle salle)", response.getTitle());
        assertEquals(AnnouncementPriority.IMPORTANTE, response.getPriority());
        assertEquals(LocalDateTime.of(2026, 11, 20, 9, 0), response.getPublishedAt());
    }

    @Test
    @DisplayName("delete - Échec 404 : annonce inexistante")
    void delete_NotFound() {
        when(announcementRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> announcementService.delete(404L));
        verify(announcementRepository, never()).delete(any());
    }

    // ---------- PGDI2026-99 : médias ----------

    private AnnouncementRequestDTO withMedia(AnnouncementMediaType type, String url, boolean remove) {
        return new AnnouncementRequestDTO("Journée portes ouvertes", "Programme de la journée", AnnouncementPriority.IMPORTANTE,
                true, null, type, url, remove);
    }

    @Test
    @DisplayName("update - Un lien https devient le média de l'annonce et remplace le fichier déposé")
    void update_ExternalUrlReplacesUploadedFile() {
        Announcement existing = announcement(7L, "JPO", false);
        existing.setMediaType(AnnouncementMediaType.IMAGE);
        existing.setMediaFile("old.png");
        when(announcementRepository.findById(7L)).thenReturn(Optional.of(existing));
        when(announcementRepository.save(existing)).thenReturn(existing);

        AnnouncementResponseDTO response = announcementService.update(7L,
                withMedia(AnnouncementMediaType.VIDEO, "  https://www.youtube.com/watch?v=dQw4w9WgXcQ ", false));

        assertEquals(AnnouncementMediaType.VIDEO, response.getMediaType());
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", response.getMediaUrl());
        assertFalse(response.isMediaUploaded());
        assertNull(existing.getMediaFile());
        verify(mediaStorage).deleteQuietly("old.png");
    }

    @Test
    @DisplayName("update - Sans lien ni removeMedia, le fichier déjà déposé est conservé")
    void update_KeepsUploadedFile() {
        Announcement existing = announcement(7L, "JPO", false);
        existing.setMediaType(AnnouncementMediaType.IMAGE);
        existing.setMediaFile("11111111-2222-3333-4444-555555555555.gif");
        when(announcementRepository.findById(7L)).thenReturn(Optional.of(existing));
        when(announcementRepository.save(existing)).thenReturn(existing);

        AnnouncementResponseDTO response = announcementService.update(7L, withMedia(null, null, false));

        assertEquals("/api/actualites/media/11111111-2222-3333-4444-555555555555.gif", response.getMediaUrl());
        assertTrue(response.isMediaUploaded());
        verify(mediaStorage, never()).deleteQuietly(any());
    }

    @Test
    @DisplayName("update - removeMedia retire le média et supprime le fichier du volume")
    void update_RemoveMedia() {
        Announcement existing = announcement(7L, "JPO", false);
        existing.setMediaType(AnnouncementMediaType.VIDEO);
        existing.setMediaFile("video.mp4");
        when(announcementRepository.findById(7L)).thenReturn(Optional.of(existing));
        when(announcementRepository.save(existing)).thenReturn(existing);

        AnnouncementResponseDTO response = announcementService.update(7L, withMedia(null, null, true));

        assertNull(response.getMediaType());
        assertNull(response.getMediaUrl());
        verify(mediaStorage).deleteQuietly("video.mp4");
    }

    @Test
    @DisplayName("create - Échec 400 : lien javascript: refusé, lien sans type refusé")
    void create_RejectsInvalidMediaLinks() {
        when(userRepository.findByEmail("chef@pgdi.test")).thenReturn(Optional.of(chef));

        assertThrows(BadRequestException.class, () -> announcementService.create(
                withMedia(AnnouncementMediaType.IMAGE, "javascript:alert(1)", false), "chef@pgdi.test"));
        assertThrows(BadRequestException.class, () -> announcementService.create(
                withMedia(null, "https://exemple.ma/affiche.png", false), "chef@pgdi.test"));
        verify(announcementRepository, never()).save(any());
    }

    @Test
    @DisplayName("uploadMedia - Le nouveau fichier remplace l'ancien, qui est supprimé")
    void uploadMedia_ReplacesPreviousFile() throws Exception {
        Announcement existing = announcement(9L, "Affiche", true);
        existing.setMediaType(AnnouncementMediaType.IMAGE);
        existing.setMediaFile("ancienne.png");
        MockMultipartFile file = new MockMultipartFile("file", "affiche.gif", "image/gif", "GIF89a...".getBytes());
        when(announcementRepository.findById(9L)).thenReturn(Optional.of(existing));
        when(mediaStorage.store(file)).thenReturn(
                new AnnouncementMediaStorageService.StoredMedia("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.gif", AnnouncementMediaType.IMAGE));
        when(announcementRepository.save(existing)).thenReturn(existing);

        AnnouncementResponseDTO response = announcementService.uploadMedia(9L, file);

        assertEquals("/api/actualites/media/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.gif", response.getMediaUrl());
        assertEquals(AnnouncementMediaType.IMAGE, response.getMediaType());
        verify(mediaStorage).deleteQuietly("ancienne.png");
    }

    @Test
    @DisplayName("delete - Le fichier média de l'annonce est supprimé avec elle")
    void delete_RemovesMediaFile() {
        Announcement existing = announcement(3L, "Ancienne", false);
        existing.setMediaFile("photo.jpg");
        when(announcementRepository.findById(3L)).thenReturn(Optional.of(existing));

        announcementService.delete(3L);

        verify(announcementRepository).delete(existing);
        verify(mediaStorage).deleteQuietly("photo.jpg");
    }
}
