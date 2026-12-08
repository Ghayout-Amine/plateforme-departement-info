package ma.ump.deptinfo.backend.services.ai.assistant;

import ma.ump.deptinfo.backend.dtos.AbsenceResponseDTO;
import ma.ump.deptinfo.backend.dtos.ContactMessageResponseDTO;
import ma.ump.deptinfo.backend.dtos.DashboardKpiDTO;
import ma.ump.deptinfo.backend.dtos.DashboardStatsDTO;
import ma.ump.deptinfo.backend.dtos.InternshipResponseDTO;
import ma.ump.deptinfo.backend.dtos.JobOfferDto;
import ma.ump.deptinfo.backend.dtos.PlanningResponseDTO;
import ma.ump.deptinfo.backend.dtos.ReleveNotesResponseDTO;
import ma.ump.deptinfo.backend.dtos.ResourceResponseDTO;
import ma.ump.deptinfo.backend.entities.AbsenceStatus;
import ma.ump.deptinfo.backend.entities.InternshipStatus;
import ma.ump.deptinfo.backend.entities.MessageStatus;
import ma.ump.deptinfo.backend.entities.PlanningStatus;
import ma.ump.deptinfo.backend.entities.Role;
import ma.ump.deptinfo.backend.repositories.ModuleCoursRepository;
import ma.ump.deptinfo.backend.services.AbsenceService;
import ma.ump.deptinfo.backend.services.ContactMessageService;
import ma.ump.deptinfo.backend.services.DashboardStatsService;
import ma.ump.deptinfo.backend.services.InternshipService;
import ma.ump.deptinfo.backend.services.JobOfferService;
import ma.ump.deptinfo.backend.services.PlanningService;
import ma.ump.deptinfo.backend.services.ReleveNotesService;
import ma.ump.deptinfo.backend.services.ResourceService;
import ma.ump.deptinfo.backend.services.ai.AiText;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Assistant PGDI (agent IA n°1) : outils branchés sur les vrais services métier.
 *
 * Chaque outil est réservé à certains rôles et reçoit l'e-mail du JWT : un étudiant ne peut lire que
 * ses propres notes, absences, séances et stages, même si on demande au modèle autre chose.
 * Les résultats sont des textes courts, sans identifiants techniques, pour économiser le quota.
 */
@Component
public class AssistantToolbox {

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm");

    private static final Set<Role> STUDENT = EnumSet.of(Role.ETUDIANT);
    private static final Set<Role> TEACHER = EnumSet.of(Role.ENSEIGNANT);
    private static final Set<Role> STUDENT_TEACHER = EnumSet.of(Role.ETUDIANT, Role.ENSEIGNANT);
    private static final Set<Role> MANAGERS = EnumSet.of(Role.ADMIN, Role.CHEF_DEPARTEMENT);

    private static final Map<String, String> DAYS = Map.of(
            "MONDAY", "lundi", "TUESDAY", "mardi", "WEDNESDAY", "mercredi", "THURSDAY", "jeudi",
            "FRIDAY", "vendredi", "SATURDAY", "samedi", "SUNDAY", "dimanche");

    private static final Map<InternshipStatus, String> INTERNSHIP_STATUS = Map.of(
            InternshipStatus.PENDING_VALIDATION, "en attente de validation",
            InternshipStatus.VALIDATED, "convention validée",
            InternshipStatus.REJECTED, "refusé",
            InternshipStatus.IN_PROGRESS, "en cours",
            InternshipStatus.COMPLETED, "terminé");

    private final ReleveNotesService releveNotesService;
    private final AbsenceService absenceService;
    private final PlanningService planningService;
    private final InternshipService internshipService;
    private final JobOfferService jobOfferService;
    private final ResourceService resourceService;
    private final DashboardStatsService dashboardStatsService;
    private final ContactMessageService contactMessageService;
    private final ModuleCoursRepository moduleCoursRepository;

    private final List<AssistantTool> tools;

    public AssistantToolbox(ReleveNotesService releveNotesService, AbsenceService absenceService,
                            PlanningService planningService, InternshipService internshipService,
                            JobOfferService jobOfferService, ResourceService resourceService,
                            DashboardStatsService dashboardStatsService, ContactMessageService contactMessageService,
                            ModuleCoursRepository moduleCoursRepository) {
        this.releveNotesService = releveNotesService;
        this.absenceService = absenceService;
        this.planningService = planningService;
        this.internshipService = internshipService;
        this.jobOfferService = jobOfferService;
        this.resourceService = resourceService;
        this.dashboardStatsService = dashboardStatsService;
        this.contactMessageService = contactMessageService;
        this.moduleCoursRepository = moduleCoursRepository;
        this.tools = List.of(
                tool("releve_notes", "Relevé de notes",
                        "Relevé de notes de l'étudiant connecté pour un semestre (moyennes par module, moyenne du semestre, décision, mention).",
                        Map.of("semestre", param("string", "Semestre de S1 à S6, par exemple S3"
                                + " (S1/S2 en 1re année, S3/S4 en 2e, S5/S6 en 3e)."))
                        , List.of("semestre"), STUDENT, this::releveNotes),
                tool("mes_absences", "Mes absences",
                        "Absences de l'étudiant connecté avec la date, le module et l'état du justificatif.",
                        Map.of(), List.of(), STUDENT, this::absences),
                tool("emploi_du_temps", "Emploi du temps",
                        "Séances de la semaine de l'utilisateur connecté (groupe de l'étudiant ou cours de l'enseignant).",
                        Map.of("date", param("string", "Un jour de la semaine voulue au format AAAA-MM-JJ."
                                + " Laisser vide pour la semaine en cours.")),
                        List.of(), STUDENT_TEACHER, this::planning),
                tool("mes_stages", "Mes stages",
                        "Stages et PFE déclarés par l'étudiant connecté : statut, entreprise, dates, encadrant, soutenance.",
                        Map.of(), List.of(), STUDENT, this::myInternships),
                tool("offres_stage", "Offres de stage",
                        "Recherche d'offres de stage externes (Jooble / JSearch) par mot-clé et ville.",
                        Map.of("motCle", param("string", "Mot-clé, par exemple « développeur Java » ou « data »."),
                                "ville", param("string", "Ville ou pays, par exemple « Casablanca » ou « Maroc».")),
                        List.of(), STUDENT, this::jobOffers),
                tool("stages_encadres", "Stages encadrés",
                        "Stages et PFE encadrés par l'enseignant connecté, avec leur statut et la soutenance.",
                        Map.of(), List.of(), TEACHER, this::supervisedInternships),
                tool("mes_ressources", "Ressources pédagogiques",
                        "Ressources pédagogiques publiées par l'enseignant connecté (cours, TD, TP…), par module.",
                        Map.of(), List.of(), TEACHER, this::resources),
                tool("tableau_de_bord", "Tableau de bord",
                        "Indicateurs du département : stages à valider, stages actifs, candidatures, messages non lus, examens à venir.",
                        Map.of(), List.of(), MANAGERS, this::dashboard),
                tool("stages_departement", "Stages du département",
                        "Liste des stages et PFE du département, filtrable par statut.",
                        Map.of("statut", Map.of("type", "string",
                                "enum", List.of("PENDING_VALIDATION", "VALIDATED", "REJECTED", "IN_PROGRESS", "COMPLETED"),
                                "description", "Statut à filtrer. Laisser vide pour tous les stages.")),
                        List.of(), MANAGERS, this::departmentInternships),
                tool("messages_contact", "Messages de contact",
                        "Derniers messages reçus par le formulaire de contact public, filtrables par statut.",
                        Map.of("statut", Map.of("type", "string", "enum", List.of("NEW", "READ", "REPLIED", "ARCHIVED"),
                                "description", "NEW pour les non lus. Laisser vide pour tous les messages.")),
                        List.of(), MANAGERS, this::contactMessages));
    }

    public List<AssistantTool> forRole(Role role) {
        return tools.stream().filter(t -> t.allowedFor(role)).toList();
    }

    // ------------------------------------------------------------------ étudiant

    String releveNotes(Map<String, Object> args, String email) {
        String semester = text(args, "semestre").toUpperCase(Locale.ROOT);
        ReleveNotesResponseDTO releve = releveNotesService.getMyReleveNotes(semester, email);
        StringBuilder out = new StringBuilder("Relevé ").append(releve.semester()).append('\n');
        for (ReleveNotesResponseDTO.ModuleResultDTO m : releve.modules()) {
            out.append("- ").append(m.name()).append(" (").append(m.code()).append(") : ")
                    .append(score(m.score())).append("/20, ").append(Objects.toString(m.status(), "")).append('\n');
        }
        out.append("Moyenne du semestre : ").append(score(releve.semesterAverage())).append("/20");
        if (releve.decision() != null) out.append(" ; décision : ").append(releve.decision());
        if (releve.mention() != null) out.append(" ; mention : ").append(releve.mention());
        return out.toString();
    }

    String absences(Map<String, Object> args, String email) {
        List<AbsenceResponseDTO> list = absenceService.getMyAbsences(email);
        if (list.isEmpty()) return "Aucune absence enregistrée.";
        Map<Long, String> modules = moduleNames(list.stream().map(AbsenceResponseDTO::moduleId).toList());
        long unjustified = list.stream().filter(a -> a.status() == AbsenceStatus.UNJUSTIFIED).count();
        long pending = list.stream().filter(a -> a.status() == AbsenceStatus.PENDING_JUSTIFICATION).count();
        StringBuilder out = new StringBuilder(list.size() + " absence(s) : " + unjustified + " non justifiée(s), "
                + pending + " justificatif(s) en attente.\n");
        list.stream()
                .sorted(Comparator.comparing(AbsenceResponseDTO::date, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(30)
                .forEach(a -> out.append("- ").append(date(a.date()))
                        .append(a.sessionTime() == null ? "" : " " + a.sessionTime())
                        .append(", ").append(modules.getOrDefault(a.moduleId(), "module non précisé"))
                        .append(" : ").append(absenceStatus(a.status())).append('\n'));
        return out.toString().trim();
    }

    String planning(Map<String, Object> args, String email) {
        LocalDate day = parseDate(text(args, "date"));
        List<PlanningResponseDTO> sessions = planningService.getMyPlannings(email, day);
        if (sessions.isEmpty()) return "Aucune séance prévue cette semaine-là.";
        StringBuilder out = new StringBuilder();
        sessions.stream()
                .sorted(Comparator.comparing(PlanningResponseDTO::getSessionDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(PlanningResponseDTO::getStartTime, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(40)
                .forEach(s -> out.append("- ")
                        .append(s.getSessionDate() != null ? dayName(s.getSessionDate()) + " " + date(s.getSessionDate())
                                : DAYS.getOrDefault(Objects.toString(s.getDayOfWeek(), ""), Objects.toString(s.getDayOfWeek(), "")))
                        .append(" ").append(hour(s)).append(" : ")
                        .append(s.getSessionType() == null ? "" : s.getSessionType().name() + " ")
                        .append(Objects.toString(s.getModuleNom(), "")).append(" (").append(Objects.toString(s.getModuleCode(), "")).append(")")
                        .append(s.getSalleName() == null ? "" : ", salle " + s.getSalleName())
                        .append(s.getGroupeName() == null ? "" : ", groupe " + s.getGroupeName())
                        .append(s.getTeacherName() == null ? "" : ", " + s.getTeacherName())
                        .append(s.getStatus() == PlanningStatus.CANCELLED ? " [ANNULÉE]" : "")
                        .append('\n'));
        return out.toString().trim();
    }

    String myInternships(Map<String, Object> args, String email) {
        return internships(internshipService.getMyInternships(email), false);
    }

    String jobOffers(Map<String, Object> args, String email) {
        List<JobOfferDto> offers = jobOfferService.searchOffers(text(args, "motCle"), text(args, "ville"));
        if (offers.isEmpty()) return "Aucune offre trouvée pour cette recherche.";
        StringBuilder out = new StringBuilder();
        offers.stream().limit(8).forEach(o -> out.append("- ").append(AiText.asData(o.getTitle(), 120))
                .append(" — ").append(AiText.asData(o.getCompany(), 80))
                .append(o.getLocation() == null ? "" : ", " + AiText.asData(o.getLocation(), 60))
                .append(o.getPostedDate() == null || o.getPostedDate().isBlank() ? "" : " (publiée le " + o.getPostedDate() + ")")
                .append(o.getUrl() == null ? "" : " : " + o.getUrl())
                .append('\n'));
        return out.toString().trim();
    }

    // ------------------------------------------------------------------ enseignant

    String supervisedInternships(Map<String, Object> args, String email) {
        return internships(internshipService.getSupervisedInternships(email), true);
    }

    String resources(Map<String, Object> args, String email) {
        List<ResourceResponseDTO> list = resourceService.list(null, null, email);
        if (list.isEmpty()) return "Aucune ressource pédagogique publiée.";
        Map<String, List<ResourceResponseDTO>> byModule = list.stream().collect(Collectors.groupingBy(
                r -> Objects.toString(r.moduleName(), "Sans module") + " (" + Objects.toString(r.moduleCode(), "-") + ")",
                LinkedHashMap::new, Collectors.toList()));
        StringBuilder out = new StringBuilder(list.size() + " ressource(s).\n");
        byModule.forEach((module, items) -> {
            out.append(module).append(" :\n");
            items.stream().limit(10).forEach(r -> out.append("  - ").append(r.type()).append(" « ")
                    .append(AiText.asData(r.title(), 100)).append(" »")
                    .append(r.published() ? "" : " (brouillon)")
                    .append(r.createdAt() == null ? "" : ", " + date(r.createdAt().toLocalDate())).append('\n'));
        });
        return out.toString().trim();
    }

    // ------------------------------------------------------------------ chef / admin

    String dashboard(Map<String, Object> args, String email) {
        DashboardStatsDTO stats = dashboardStatsService.getStats(email);
        StringBuilder out = new StringBuilder("Indicateurs :\n");
        for (DashboardKpiDTO kpi : stats.kpis()) {
            out.append("- ").append(kpi.label()).append(" : ").append(kpi.value())
                    .append(kpi.sub() == null || kpi.sub().isBlank() ? "" : " (" + kpi.sub() + ")").append('\n');
        }
        if (stats.internshipsByStatus() != null && !stats.internshipsByStatus().isEmpty()) {
            out.append("Stages par statut : ").append(stats.internshipsByStatus().entrySet().stream()
                    .map(e -> internshipStatus(e.getKey()) + " " + e.getValue()).collect(Collectors.joining(", "))).append('\n');
        }
        if (stats.applicationsByStatus() != null && !stats.applicationsByStatus().isEmpty()) {
            out.append("Candidatures suivies par statut : ").append(stats.applicationsByStatus().entrySet().stream()
                    .map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", "))).append('\n');
        }
        out.append("Étudiants qui suivent des offres : ").append(stats.studentsTrackingOffers());
        return out.toString();
    }

    String departmentInternships(Map<String, Object> args, String email) {
        InternshipStatus status = enumValue(InternshipStatus.class, text(args, "statut"));
        return internships(internshipService.getInternships(status), true);
    }

    String contactMessages(Map<String, Object> args, String email) {
        MessageStatus status = enumValue(MessageStatus.class, text(args, "statut"));
        var page = contactMessageService.getMessages(status,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt")));
        if (page.isEmpty()) return status == MessageStatus.NEW ? "Aucun message non lu." : "Aucun message reçu.";
        StringBuilder out = new StringBuilder(page.getTotalElements() + " message(s)"
                + (status == null ? "" : " au statut " + status) + ", les 10 plus récents :\n");
        for (ContactMessageResponseDTO m : page.getContent()) {
            out.append("- ").append(m.getCreatedAt() == null ? "" : date(m.getCreatedAt().toLocalDate()) + ", ")
                    .append(AiText.asData(m.getFullName(), 60)).append(" — « ")
                    .append(AiText.asData(m.getSubject(), 100)).append(" » : ")
                    .append(AiText.asData(m.getMessage(), 160))
                    .append(" [").append(m.getStatus()).append("]\n");
        }
        return out.toString().trim();
    }

    // ------------------------------------------------------------------ utilitaires

    private String internships(List<InternshipResponseDTO> list, boolean withStudent) {
        if (list.isEmpty()) return "Aucun stage trouvé.";
        StringBuilder out = new StringBuilder(list.size() + " stage(s) :\n");
        list.stream().limit(15).forEach(i -> {
            out.append("- ").append(i.getInternshipType() == null ? "Stage" : i.getInternshipType().name().equals("PFE") ? "PFE" : "Stage");
            if (withStudent && i.getStudentName() != null) out.append(" de ").append(i.getStudentName());
            out.append(" : « ").append(AiText.asData(i.getSubject(), 120)).append(" »")
                    .append(i.getCompanyName() == null ? "" : " chez " + AiText.asData(i.getCompanyName(), 80))
                    .append(i.getCompanyCity() == null ? "" : " (" + AiText.asData(i.getCompanyCity(), 40) + ")")
                    .append(", du ").append(date(i.getStartDate())).append(" au ").append(date(i.getEndDate()))
                    .append(", ").append(internshipStatus(i.getStatus() == null ? null : i.getStatus().name()));
            if (i.getSupervisorName() != null) out.append(", encadrant ").append(i.getSupervisorName());
            if (i.getValidationComment() != null && !i.getValidationComment().isBlank()) {
                out.append(", commentaire : ").append(AiText.asData(i.getValidationComment(), 120));
            }
            if (i.getDefense() != null && i.getDefense().getDefenseDate() != null) {
                out.append(", soutenance le ").append(date(i.getDefense().getDefenseDate()))
                        .append(i.getDefense().getStartTime() == null ? "" : " à " + i.getDefense().getStartTime().format(HOUR));
            }
            out.append('\n');
        });
        return out.toString().trim();
    }

    private Map<Long, String> moduleNames(List<Long> ids) {
        Map<Long, String> names = new HashMap<>();
        List<Long> distinct = ids.stream().filter(Objects::nonNull).distinct().toList();
        moduleCoursRepository.findAllById(distinct)
                .forEach(m -> names.put(m.getId(), m.getNom() + " (" + m.getCode() + ")"));
        return names;
    }

    private static AssistantTool tool(String name, String label, String description, Map<String, Object> properties,
                                      List<String> required, Set<Role> roles, AssistantTool.Executor executor) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (!required.isEmpty()) schema.put("required", required);
        return new AssistantTool(name, label, description, schema, roles, executor);
    }

    private static Map<String, Object> param(String type, String description) {
        return Map.of("type", type, "description", description);
    }

    static String text(Map<String, Object> args, String key) {
        Object value = args == null ? null : args.get(key);
        return value == null ? "" : String.valueOf(value).trim();
    }

    static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    static <E extends Enum<E>> E enumValue(Class<E> type, String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String date(LocalDate d) {
        return d == null ? "?" : d.format(DATE);
    }

    private static String dayName(LocalDate d) {
        return DAYS.getOrDefault(d.getDayOfWeek().name(), "");
    }

    private static String hour(PlanningResponseDTO s) {
        Function<java.time.LocalTime, String> f = t -> t == null ? "?" : t.format(HOUR);
        return f.apply(s.getStartTime()) + "-" + f.apply(s.getEndTime());
    }

    private static String score(BigDecimal value) {
        return value == null ? "non disponible" : value.stripTrailingZeros().toPlainString();
    }

    private static String absenceStatus(AbsenceStatus status) {
        if (status == null) return "statut inconnu";
        return switch (status) {
            case UNJUSTIFIED -> "non justifiée";
            case PENDING_JUSTIFICATION -> "justificatif en attente de validation";
            case JUSTIFIED -> "justifiée";
        };
    }

    private static String internshipStatus(String status) {
        InternshipStatus value = enumValue(InternshipStatus.class, status);
        return value == null ? Objects.toString(status, "statut inconnu") : INTERNSHIP_STATUS.get(value);
    }

    /** Pour les tests : tous les noms d'outils, dans l'ordre. */
    List<String> allNames() {
        List<String> names = new ArrayList<>();
        tools.forEach(t -> names.add(t.name()));
        return names;
    }
}
