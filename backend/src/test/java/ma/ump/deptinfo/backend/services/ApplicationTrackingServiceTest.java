package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.ApplicationTrackingRequestDTO;
import ma.ump.deptinfo.backend.dtos.ApplicationTrackingResponseDTO;
import ma.ump.deptinfo.backend.dtos.ApplicationTrackingUpdateDTO;
import ma.ump.deptinfo.backend.entities.ApplicationStatus;
import ma.ump.deptinfo.backend.entities.ApplicationTracking;
import ma.ump.deptinfo.backend.entities.Student;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.ApplicationTrackingRepository;
import ma.ump.deptinfo.backend.repositories.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** PGDI2026-102 (US67) : favoris et suivi des candidatures. */
@ExtendWith(MockitoExtension.class)
class ApplicationTrackingServiceTest {

    private static final String EMAIL = "o.tazi@etu.pgdi.test";
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    private static final String URL = "https://ma.jooble.org/desc/123";

    @Mock private ApplicationTrackingRepository trackingRepository;
    @Mock private StudentRepository studentRepository;

    private ApplicationTrackingService service;
    private Student student;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneId.of("UTC"));
        service = new ApplicationTrackingService(trackingRepository, studentRepository, clock);
        student = new Student();
        ReflectionTestUtils.setField(student, "id", 5L);
    }

    private void givenStudent() {
        when(studentRepository.findByUserEmail(EMAIL)).thenReturn(Optional.of(student));
    }

    private static ApplicationTrackingRequestDTO offer(String url, ApplicationStatus status) {
        return new ApplicationTrackingRequestDTO("Stage PFE — Développeur Java", " ", "Casablanca", url,
                "Jooble", "jooble-123", "Spring Boot, Angular", "2026-11-28", status, null);
    }

    private static ApplicationTracking tracking(ApplicationStatus status) {
        ApplicationTracking t = new ApplicationTracking();
        ReflectionTestUtils.setField(t, "id", 42L);
        t.setPositionTitle("Stage Java");
        t.setCompanyName("Acme");
        t.setOfferUrl(URL);
        t.setStatus(status);
        return t;
    }

    @Test
    @DisplayName("ajout d'une offre : « À voir » par défaut, entreprise et date reprises de l'offre")
    void addNewOffer() {
        givenStudent();
        when(trackingRepository.findByStudentIdAndOfferUrl(5L, URL)).thenReturn(Optional.empty());
        when(trackingRepository.countByStudentId(5L)).thenReturn(0L);
        when(trackingRepository.save(any(ApplicationTracking.class))).thenAnswer(inv -> inv.getArgument(0));

        ApplicationTrackingService.AddResult result = service.add(EMAIL, offer(URL, null));

        assertTrue(result.created());
        ApplicationTrackingResponseDTO t = result.tracking();
        assertEquals(ApplicationStatus.TO_REVIEW, t.status());
        assertNull(t.appliedAt());
        assertEquals("Entreprise non précisée", t.company(), "entreprise vide remplacée");
        assertEquals(LocalDate.of(2026, 11, 28), t.postedDate());
        assertEquals("Jooble", t.source());
    }

    @Test
    @DisplayName("même offre ajoutée deux fois : l'existante est renvoyée, pas de doublon")
    void addTwiceReturnsExisting() {
        givenStudent();
        when(trackingRepository.findByStudentIdAndOfferUrl(5L, URL)).thenReturn(Optional.of(tracking(ApplicationStatus.TO_REVIEW)));

        ApplicationTrackingService.AddResult result = service.add(EMAIL, offer(URL, null));

        assertFalse(result.created());
        assertEquals(42L, result.tracking().id());
        verify(trackingRepository, never()).save(any());
    }

    @Test
    @DisplayName("« J'ai postulé » sur une offre déjà en favori : passe à « Postulé » avec la date du jour")
    void markExistingFavoriteAsApplied() {
        givenStudent();
        ApplicationTracking existing = tracking(ApplicationStatus.TO_REVIEW);
        when(trackingRepository.findByStudentIdAndOfferUrl(5L, URL)).thenReturn(Optional.of(existing));

        ApplicationTrackingService.AddResult result = service.add(EMAIL, offer(URL, ApplicationStatus.SENT));

        assertFalse(result.created());
        assertEquals(ApplicationStatus.SENT, existing.getStatus());
        assertEquals(TODAY, existing.getAppliedAt());
    }

    @Test
    @DisplayName("candidature trouvée ailleurs (sans lien) : source « Manuel »")
    void addManualApplication() {
        givenStudent();
        when(trackingRepository.countByStudentId(5L)).thenReturn(3L);
        when(trackingRepository.save(any(ApplicationTracking.class))).thenAnswer(inv -> inv.getArgument(0));

        ApplicationTrackingRequestDTO manual = new ApplicationTrackingRequestDTO("Stage DevOps", "CloudOps", null, null,
                null, null, null, null, ApplicationStatus.SENT, "Envoyé par e-mail au RH");
        ApplicationTrackingResponseDTO t = service.add(EMAIL, manual).tracking();

        assertEquals("Manuel", t.source());
        assertEquals(ApplicationStatus.SENT, t.status());
        assertEquals(TODAY, t.appliedAt());
        verify(trackingRepository, never()).findByStudentIdAndOfferUrl(anyLong(), anyString());
    }

    @Test
    @DisplayName("lien non http(s) refusé (aucun « javascript: » enregistré)")
    void rejectsDangerousLink() {
        givenStudent();
        assertThrows(BadRequestException.class, () -> service.add(EMAIL, offer("javascript:alert(1)", null)));
        verify(trackingRepository, never()).save(any());
    }

    @Test
    @DisplayName("limite de 300 offres suivies par étudiant")
    void limitPerStudent() {
        givenStudent();
        when(trackingRepository.findByStudentIdAndOfferUrl(5L, URL)).thenReturn(Optional.empty());
        when(trackingRepository.countByStudentId(5L)).thenReturn(300L);

        assertThrows(BadRequestException.class, () -> service.add(EMAIL, offer(URL, null)));
    }

    @Test
    @DisplayName("étapes : la date de candidature est fixée une fois, effacée en revenant à « À voir »")
    void statusTransitions() {
        givenStudent();
        ApplicationTracking t = tracking(ApplicationStatus.TO_REVIEW);
        when(trackingRepository.findByIdAndStudentId(42L, 5L)).thenReturn(Optional.of(t));
        when(trackingRepository.save(t)).thenReturn(t);

        service.update(EMAIL, 42L, new ApplicationTrackingUpdateDTO(ApplicationStatus.SENT, null, null, null));
        assertEquals(TODAY, t.getAppliedAt());

        t.setAppliedAt(LocalDate.of(2026, 11, 20));
        service.update(EMAIL, 42L, new ApplicationTrackingUpdateDTO(ApplicationStatus.INTERVIEW, "Entretien technique",
                LocalDate.of(2026, 12, 8), null));
        assertEquals(LocalDate.of(2026, 11, 20), t.getAppliedAt(), "date de candidature conservée");
        assertEquals("Entretien technique", t.getNotes());
        assertEquals(LocalDate.of(2026, 12, 8), t.getNextStepAt());

        service.update(EMAIL, 42L, new ApplicationTrackingUpdateDTO(ApplicationStatus.TO_REVIEW, " ", null, true));
        assertNull(t.getAppliedAt());
        assertNull(t.getNotes(), "note vide effacée");
        assertNull(t.getNextStepAt(), "échéance effacée");
    }

    @Test
    @DisplayName("un étudiant ne peut pas modifier ou supprimer l'offre d'un autre (404)")
    void cannotTouchOthersTracking() {
        givenStudent();
        when(trackingRepository.findByIdAndStudentId(99L, 5L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.update(EMAIL, 99L, new ApplicationTrackingUpdateDTO(ApplicationStatus.SENT, null, null, null)));
        assertThrows(ResourceNotFoundException.class, () -> service.delete(EMAIL, 99L));
        verify(trackingRepository, never()).delete(any());
    }

    @Test
    @DisplayName("compte sans profil étudiant : message clair (400)")
    void noStudentProfile() {
        when(studentRepository.findByUserEmail("prof@pgdi.test")).thenReturn(Optional.empty());
        assertThrows(BadRequestException.class, () -> service.getMine("prof@pgdi.test", null));
    }

    @Test
    @DisplayName("liste filtrée par étape")
    void listByStatus() {
        givenStudent();
        when(trackingRepository.findByStudentIdAndStatusOrderByUpdatedAtDesc(5L, ApplicationStatus.SENT))
                .thenReturn(java.util.List.of(tracking(ApplicationStatus.SENT)));

        assertEquals(1, service.getMine(EMAIL, ApplicationStatus.SENT).size());
        verify(trackingRepository, never()).findByStudentIdOrderByUpdatedAtDesc(anyLong());
    }
}
