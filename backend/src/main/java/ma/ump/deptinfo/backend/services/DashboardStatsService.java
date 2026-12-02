package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.ApplicationTrackingResponseDTO;
import ma.ump.deptinfo.backend.dtos.DashboardKpiDTO;
import ma.ump.deptinfo.backend.dtos.DashboardStatsDTO;
import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/**
 * PGDI2026-102 (US60/US61) : indicateurs du tableau de bord calculés côté serveur, selon le rôle.
 * Une seule requête remplace les nombreux appels que le tableau de bord faisait pour compter.
 * <ul>
 *   <li>Chef / admin : étudiants, enseignants, stages à valider, examens à venir, candidatures des étudiants ;</li>
 *   <li>Enseignant : séances de la semaine, examens à venir, offre de formation, annonces ;</li>
 *   <li>Étudiant : favoris « À voir », candidatures envoyées, entretiens, stage / PFE, examens à venir.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class DashboardStatsService {

    /** Horizon des « examens à venir » (une année universitaire). */
    static final int EXAM_HORIZON_DAYS = 365;

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;
    private final FiliereRepository filiereRepository;
    private final ModuleCoursRepository moduleRepository;
    private final InternshipRepository internshipRepository;
    private final ExamenRepository examenRepository;
    private final PlanningRepository planningRepository;
    private final ContactMessageRepository contactMessageRepository;
    private final AnnouncementRepository announcementRepository;
    private final ApplicationTrackingRepository trackingRepository;
    private final JobOfferService jobOfferService;
    private final Clock clock;

    @Autowired
    public DashboardStatsService(UserRepository userRepository, StudentRepository studentRepository,
                                 TeacherRepository teacherRepository, FiliereRepository filiereRepository,
                                 ModuleCoursRepository moduleRepository, InternshipRepository internshipRepository,
                                 ExamenRepository examenRepository, PlanningRepository planningRepository,
                                 ContactMessageRepository contactMessageRepository, AnnouncementRepository announcementRepository,
                                 ApplicationTrackingRepository trackingRepository, JobOfferService jobOfferService) {
        this(userRepository, studentRepository, teacherRepository, filiereRepository, moduleRepository, internshipRepository,
                examenRepository, planningRepository, contactMessageRepository, announcementRepository, trackingRepository,
                jobOfferService, Clock.systemDefaultZone());
    }

    DashboardStatsService(UserRepository userRepository, StudentRepository studentRepository,
                          TeacherRepository teacherRepository, FiliereRepository filiereRepository,
                          ModuleCoursRepository moduleRepository, InternshipRepository internshipRepository,
                          ExamenRepository examenRepository, PlanningRepository planningRepository,
                          ContactMessageRepository contactMessageRepository, AnnouncementRepository announcementRepository,
                          ApplicationTrackingRepository trackingRepository, JobOfferService jobOfferService, Clock clock) {
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
        this.filiereRepository = filiereRepository;
        this.moduleRepository = moduleRepository;
        this.internshipRepository = internshipRepository;
        this.examenRepository = examenRepository;
        this.planningRepository = planningRepository;
        this.contactMessageRepository = contactMessageRepository;
        this.announcementRepository = announcementRepository;
        this.trackingRepository = trackingRepository;
        this.jobOfferService = jobOfferService;
        this.clock = clock;
    }

    public DashboardStatsDTO getStats(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable : " + email));
        return switch (user.getRole()) {
            case ADMIN, CHEF_DEPARTEMENT -> managerStats(user.getRole());
            case ENSEIGNANT -> teacherStats(email);
            case ETUDIANT -> studentStats(email);
        };
    }

    // ---------------------------------------------------------------- chef / admin

    private DashboardStatsDTO managerStats(Role role) {
        LocalDate today = LocalDate.now(clock);
        List<Internship> internships = internshipRepository.findAllByOrderByDeclaredAtDesc();
        Map<String, Long> internshipsByStatus = countInternships(internships);
        long pending = internshipsByStatus.getOrDefault(InternshipStatus.PENDING_VALIDATION.name(), 0L);
        long active = internshipsByStatus.getOrDefault(InternshipStatus.VALIDATED.name(), 0L)
                + internshipsByStatus.getOrDefault(InternshipStatus.IN_PROGRESS.name(), 0L);

        Map<String, Long> applications = toStatusMap(trackingRepository.countByStatus());
        long studentsTracking = trackingRepository.countDistinctStudents();
        long sent = applied(applications);
        long unread = contactMessageRepository.findByStatus(MessageStatus.NEW, PageRequest.of(0, 1)).getTotalElements();
        long exams = examenRepository.search(today, today.plusDays(EXAM_HORIZON_DAYS), null, null, null).size();

        List<DashboardKpiDTO> kpis = List.of(
                new DashboardKpiDTO("students", "Étudiants", String.valueOf(studentRepository.count()),
                        studentsTracking + " suivent des offres de stage", "blue", "/students"),
                new DashboardKpiDTO("teachers", "Enseignants", String.valueOf(teacherRepository.count()),
                        filiereRepository.count() + " filières · " + moduleRepository.count() + " modules", "teal", "/teachers"),
                new DashboardKpiDTO("internships", "Stages à valider", String.valueOf(pending),
                        active + " validé(s) ou en cours", pending > 0 ? "amber" : "green", "/stages/validation"),
                new DashboardKpiDTO("applications", "Candidatures étudiants", String.valueOf(sent),
                        applications.getOrDefault(ApplicationStatus.INTERVIEW.name(), 0L) + " entretien(s) · "
                                + applications.getOrDefault(ApplicationStatus.ACCEPTED.name(), 0L) + " acceptée(s)",
                        "violet", "/stages/offres"),
                new DashboardKpiDTO("exams", "Examens à venir", String.valueOf(exams),
                        unread + " message(s) de contact non lu(s)", "blue", "/examens"));

        return new DashboardStatsDTO(role.name(), kpis, applications, internshipsByStatus, studentsTracking,
                List.of(), LocalDateTime.now(clock));
    }

    // ---------------------------------------------------------------- enseignant

    private DashboardStatsDTO teacherStats(String email) {
        LocalDate today = LocalDate.now(clock);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<Planning> week = planningRepository.findForTeacher(email, monday, monday.plusDays(6));
        long planned = week.stream().filter(p -> p.getStatus() == PlanningStatus.PLANNED).count();
        long upcoming = week.stream()
                .filter(p -> p.getStatus() == PlanningStatus.PLANNED && !p.getSessionDate().isBefore(today)).count();
        long exams = examenRepository.findForTeacher(email, today, today.plusDays(EXAM_HORIZON_DAYS)).size();

        List<DashboardKpiDTO> kpis = List.of(
                new DashboardKpiDTO("sessions", "Séances cette semaine", String.valueOf(planned),
                        upcoming + " encore à venir", "blue", "/emploi-du-temps"),
                new DashboardKpiDTO("exams", "Examens à venir", String.valueOf(exams),
                        "Calendrier des épreuves", "violet", "/examens"),
                new DashboardKpiDTO("modules", "Offre de formation", String.valueOf(moduleRepository.count()),
                        filiereRepository.count() + " filières · " + studentRepository.count() + " étudiants", "teal", "/filieres"),
                new DashboardKpiDTO("announcements", "Annonces publiées", String.valueOf(announcementRepository.count()),
                        "Actualités du département", "green", "/actualites"));

        return new DashboardStatsDTO(Role.ENSEIGNANT.name(), kpis, Map.of(), Map.of(), 0, List.of(), LocalDateTime.now(clock));
    }

    // ---------------------------------------------------------------- étudiant

    private DashboardStatsDTO studentStats(String email) {
        LocalDate today = LocalDate.now(clock);
        Optional<Student> student = studentRepository.findByUserEmail(email);
        Map<String, Long> applications = student
                .map(s -> toStatusMap(trackingRepository.countByStatusForStudent(s.getId())))
                .orElseGet(LinkedHashMap::new);
        List<Internship> internships = student
                .map(s -> internshipRepository.findByStudentIdOrderByDeclaredAtDesc(s.getId()))
                .orElse(List.of());
        List<ApplicationTrackingResponseDTO> upcoming = student
                .map(s -> trackingRepository.findUpcomingSteps(s.getId(), today).stream()
                        .limit(5).map(ApplicationTrackingResponseDTO::from).toList())
                .orElse(List.of());
        long exams = examenRepository.findForStudent(email, today, today.plusDays(EXAM_HORIZON_DAYS), EnrollmentStatus.ACTIVE).size();

        long toReview = applications.getOrDefault(ApplicationStatus.TO_REVIEW.name(), 0L);
        long sent = applied(applications);
        long interviews = applications.getOrDefault(ApplicationStatus.INTERVIEW.name(), 0L);
        long accepted = applications.getOrDefault(ApplicationStatus.ACCEPTED.name(), 0L)
                + applications.getOrDefault(ApplicationStatus.OFFER_RECEIVED.name(), 0L);
        int available = jobOfferService.cachedDefaultCount();
        Internship latest = internships.isEmpty() ? null : internships.get(0);

        List<DashboardKpiDTO> kpis = List.of(
                new DashboardKpiDTO("favorites", "Offres à voir", String.valueOf(toReview),
                        available >= 0 ? available + " offre(s) IT disponibles" : "Parcourir les offres de stage",
                        "blue", "/stages/offres"),
                new DashboardKpiDTO("applications", "Candidatures envoyées", String.valueOf(sent),
                        interviews + " entretien(s)" + (accepted > 0 ? " · " + accepted + " proposition(s)" : ""),
                        sent > 0 ? "violet" : "teal", "/stages/candidatures"),
                new DashboardKpiDTO("internship", "Mon stage / PFE",
                        latest == null ? "Aucun" : internshipLabel(latest.getStatus()),
                        latest == null ? "Déclarer une convention" : latest.getCompanyName(),
                        latest == null ? "amber" : "green", "/stages"),
                new DashboardKpiDTO("exams", "Examens à venir", String.valueOf(exams),
                        upcoming.isEmpty() ? "Aucune échéance de candidature" : upcoming.size() + " échéance(s) de candidature",
                        "blue", "/examens"));

        return new DashboardStatsDTO(Role.ETUDIANT.name(), kpis, applications, countInternships(internships), 0,
                upcoming, LocalDateTime.now(clock));
    }

    // ---------------------------------------------------------------- utilitaires

    /** Toutes les étapes, dans l'ordre de l'énumération, avec 0 pour les absentes (graphiques stables). */
    static Map<String, Long> toStatusMap(List<Object[]> rows) {
        Map<String, Long> map = new LinkedHashMap<>();
        for (ApplicationStatus s : ApplicationStatus.values()) map.put(s.name(), 0L);
        for (Object[] row : rows) {
            map.put(((ApplicationStatus) row[0]).name(), ((Number) row[1]).longValue());
        }
        return map;
    }

    static long applied(Map<String, Long> applications) {
        return applications.entrySet().stream()
                .filter(e -> ApplicationStatus.valueOf(e.getKey()).isApplied())
                .mapToLong(Map.Entry::getValue).sum();
    }

    private static Map<String, Long> countInternships(List<Internship> internships) {
        Map<String, Long> map = new LinkedHashMap<>();
        for (InternshipStatus s : InternshipStatus.values()) map.put(s.name(), 0L);
        internships.forEach(i -> map.merge(i.getStatus().name(), 1L, Long::sum));
        return map;
    }

    private static String internshipLabel(InternshipStatus status) {
        return switch (status) {
            case PENDING_VALIDATION -> "En attente";
            case VALIDATED -> "Validé";
            case REJECTED -> "Refusé";
            case IN_PROGRESS -> "En cours";
            case COMPLETED -> "Terminé";
            case CANCELLED -> "Annulé";
        };
    }
}
