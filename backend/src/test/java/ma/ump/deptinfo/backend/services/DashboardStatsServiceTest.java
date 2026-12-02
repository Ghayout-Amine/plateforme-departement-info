package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.DashboardKpiDTO;
import ma.ump.deptinfo.backend.dtos.DashboardStatsDTO;
import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/** PGDI2026-102 : GET /api/dashboard/stats — KPI calculés côté serveur selon le rôle. */
@ExtendWith(MockitoExtension.class)
class DashboardStatsServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 2);   // un mercredi

    @Mock private UserRepository userRepository;
    @Mock private StudentRepository studentRepository;
    @Mock private TeacherRepository teacherRepository;
    @Mock private FiliereRepository filiereRepository;
    @Mock private ModuleCoursRepository moduleRepository;
    @Mock private InternshipRepository internshipRepository;
    @Mock private ExamenRepository examenRepository;
    @Mock private PlanningRepository planningRepository;
    @Mock private ContactMessageRepository contactMessageRepository;
    @Mock private AnnouncementRepository announcementRepository;
    @Mock private ApplicationTrackingRepository trackingRepository;
    @Mock private JobOfferService jobOfferService;

    private DashboardStatsService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-02T09:00:00Z"), ZoneId.of("UTC"));
        service = new DashboardStatsService(userRepository, studentRepository, teacherRepository, filiereRepository,
                moduleRepository, internshipRepository, examenRepository, planningRepository, contactMessageRepository,
                announcementRepository, trackingRepository, jobOfferService, clock);
    }

    private void givenUser(String email, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setRole(role);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(u));
    }

    private static DashboardKpiDTO kpi(DashboardStatsDTO stats, String key) {
        return stats.kpis().stream().filter(k -> k.key().equals(key)).findFirst().orElseThrow();
    }

    private static Internship internship(InternshipStatus status) {
        Internship i = new Internship();
        i.setStatus(status);
        i.setCompanyName("Atlas Numérique");
        return i;
    }

    @Test
    @DisplayName("étudiant : favoris « À voir », candidatures envoyées, entretiens et stage")
    void studentKpis() {
        givenUser("etu@pgdi.test", Role.ETUDIANT);
        Student s = new Student();
        ReflectionTestUtils.setField(s, "id", 5L);
        when(studentRepository.findByUserEmail("etu@pgdi.test")).thenReturn(Optional.of(s));
        when(trackingRepository.countByStatusForStudent(5L)).thenReturn(List.of(
                new Object[]{ApplicationStatus.TO_REVIEW, 3L},
                new Object[]{ApplicationStatus.SENT, 2L},
                new Object[]{ApplicationStatus.INTERVIEW, 1L}));
        when(internshipRepository.findByStudentIdOrderByDeclaredAtDesc(5L)).thenReturn(List.of(internship(InternshipStatus.VALIDATED)));
        when(trackingRepository.findUpcomingSteps(5L, TODAY)).thenReturn(List.of());
        when(examenRepository.findForStudent(eq("etu@pgdi.test"), eq(TODAY), any(), eq(EnrollmentStatus.ACTIVE)))
                .thenReturn(List.of(new Examen(), new Examen()));
        when(jobOfferService.cachedDefaultCount()).thenReturn(18);

        DashboardStatsDTO stats = service.getStats("etu@pgdi.test");

        assertEquals("ETUDIANT", stats.role());
        assertEquals("3", kpi(stats, "favorites").value());
        assertEquals("18 offre(s) IT disponibles", kpi(stats, "favorites").sub());
        assertEquals("3", kpi(stats, "applications").value(), "SENT + INTERVIEW");
        assertTrue(kpi(stats, "applications").sub().startsWith("1 entretien"));
        assertEquals("Validé", kpi(stats, "internship").value());
        assertEquals("2", kpi(stats, "exams").value());
        assertEquals(7, stats.applicationsByStatus().size(), "toutes les étapes, même à 0");
        assertEquals(0L, stats.applicationsByStatus().get("ACCEPTED"));
        assertEquals(1L, stats.internshipsByStatus().get("VALIDATED"));
    }

    @Test
    @DisplayName("étudiant sans profil : KPI à zéro, pas d'erreur")
    void studentWithoutProfile() {
        givenUser("nouveau@pgdi.test", Role.ETUDIANT);
        when(studentRepository.findByUserEmail("nouveau@pgdi.test")).thenReturn(Optional.empty());
        when(examenRepository.findForStudent(any(), any(), any(), any())).thenReturn(List.of());
        when(jobOfferService.cachedDefaultCount()).thenReturn(-1);

        DashboardStatsDTO stats = service.getStats("nouveau@pgdi.test");

        assertEquals("0", kpi(stats, "favorites").value());
        assertEquals("Parcourir les offres de stage", kpi(stats, "favorites").sub());
        assertEquals("Aucun", kpi(stats, "internship").value());
    }

    @Test
    @DisplayName("chef de département : stages à valider, candidatures des étudiants, messages non lus")
    void managerKpis() {
        givenUser("chef@pgdi.test", Role.CHEF_DEPARTEMENT);
        when(internshipRepository.findAllByOrderByDeclaredAtDesc()).thenReturn(List.of(
                internship(InternshipStatus.PENDING_VALIDATION), internship(InternshipStatus.PENDING_VALIDATION),
                internship(InternshipStatus.IN_PROGRESS)));
        when(trackingRepository.countByStatus()).thenReturn(List.of(
                new Object[]{ApplicationStatus.TO_REVIEW, 10L},
                new Object[]{ApplicationStatus.SENT, 6L},
                new Object[]{ApplicationStatus.ACCEPTED, 1L}));
        when(trackingRepository.countDistinctStudents()).thenReturn(4L);
        when(contactMessageRepository.findByStatus(eq(MessageStatus.NEW), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 1), 2));
        when(examenRepository.search(eq(TODAY), any(), isNull(), isNull(), isNull())).thenReturn(List.of(new Examen()));
        when(studentRepository.count()).thenReturn(120L);
        when(teacherRepository.count()).thenReturn(14L);
        when(filiereRepository.count()).thenReturn(5L);
        when(moduleRepository.count()).thenReturn(17L);

        DashboardStatsDTO stats = service.getStats("chef@pgdi.test");

        assertEquals("120", kpi(stats, "students").value());
        assertEquals("4 suivent des offres de stage", kpi(stats, "students").sub());
        assertEquals("2", kpi(stats, "internships").value());
        assertEquals("amber", kpi(stats, "internships").tone());
        assertEquals("1 validé(s) ou en cours", kpi(stats, "internships").sub());
        assertEquals("7", kpi(stats, "applications").value(), "SENT + ACCEPTED, sans les « À voir »");
        assertEquals("2 message(s) de contact non lu(s)", kpi(stats, "exams").sub());
        assertEquals(4L, stats.studentsTrackingOffers());
    }

    @Test
    @DisplayName("enseignant : séances de la semaine (hors annulées) et examens à venir")
    void teacherKpis() {
        givenUser("prof@pgdi.test", Role.ENSEIGNANT);
        Planning past = new Planning();
        past.setStatus(PlanningStatus.PLANNED);
        past.setSessionDate(TODAY.minusDays(1));
        Planning next = new Planning();
        next.setStatus(PlanningStatus.PLANNED);
        next.setSessionDate(TODAY.plusDays(1));
        Planning cancelled = new Planning();
        cancelled.setStatus(PlanningStatus.CANCELLED);
        cancelled.setSessionDate(TODAY.plusDays(2));
        when(planningRepository.findForTeacher("prof@pgdi.test", LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 6)))
                .thenReturn(List.of(past, next, cancelled));
        when(examenRepository.findForTeacher(eq("prof@pgdi.test"), eq(TODAY), any())).thenReturn(List.of());
        when(moduleRepository.count()).thenReturn(17L);
        when(filiereRepository.count()).thenReturn(5L);
        when(studentRepository.count()).thenReturn(120L);
        when(announcementRepository.count()).thenReturn(3L);

        DashboardStatsDTO stats = service.getStats("prof@pgdi.test");

        assertEquals("2", kpi(stats, "sessions").value());
        assertEquals("1 encore à venir", kpi(stats, "sessions").sub());
        assertEquals("3", kpi(stats, "announcements").value());
        assertTrue(stats.applicationsByStatus().isEmpty(), "pas de candidatures pour un enseignant");
    }

    @Test
    @DisplayName("utilisateur inconnu : 404")
    void unknownUser() {
        when(userRepository.findByEmail("x@pgdi.test")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getStats("x@pgdi.test"));
    }
}
