package ma.ump.deptinfo.backend.services.ai.assistant;

import ma.ump.deptinfo.backend.dtos.DashboardKpiDTO;
import ma.ump.deptinfo.backend.dtos.DashboardStatsDTO;
import ma.ump.deptinfo.backend.dtos.JobOfferDto;
import ma.ump.deptinfo.backend.entities.InternshipStatus;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Assistant PGDI : outils par rôle et mise en forme des données envoyées au modèle. */
@ExtendWith(MockitoExtension.class)
class AssistantToolboxTest {

    @Mock private ReleveNotesService releveNotesService;
    @Mock private AbsenceService absenceService;
    @Mock private PlanningService planningService;
    @Mock private InternshipService internshipService;
    @Mock private JobOfferService jobOfferService;
    @Mock private ResourceService resourceService;
    @Mock private DashboardStatsService dashboardStatsService;
    @Mock private ContactMessageService contactMessageService;
    @Mock private ModuleCoursRepository moduleCoursRepository;

    private AssistantToolbox toolbox;

    @BeforeEach
    void setUp() {
        toolbox = new AssistantToolbox(releveNotesService, absenceService, planningService, internshipService,
                jobOfferService, resourceService, dashboardStatsService, contactMessageService, moduleCoursRepository);
    }

    private List<String> names(Role role) {
        return toolbox.forRole(role).stream().map(AssistantTool::name).toList();
    }

    @Test
    @DisplayName("chaque rôle n'a que ses outils, et chaque outil appartient à au moins un rôle")
    void toolsPerRole() {
        assertEquals(List.of("releve_notes", "mes_absences", "emploi_du_temps", "mes_stages", "offres_stage"), names(Role.ETUDIANT));
        assertEquals(List.of("emploi_du_temps", "stages_encadres", "mes_ressources"), names(Role.ENSEIGNANT));
        assertEquals(List.of("tableau_de_bord", "stages_departement", "messages_contact"), names(Role.CHEF_DEPARTEMENT));
        assertEquals(names(Role.CHEF_DEPARTEMENT), names(Role.ADMIN));
        assertTrue(toolbox.forRole(null).isEmpty());
        assertEquals(10, toolbox.allNames().size());
    }

    @Test
    @DisplayName("le schéma du relevé exige le semestre")
    void transcriptSchemaRequiresSemester() {
        AssistantTool releve = toolbox.forRole(Role.ETUDIANT).get(0);
        Map<String, Object> payload = releve.definition().toPayload();
        assertEquals("function", payload.get("type"));
        assertEquals(List.of("semestre"), releve.parameters().get("required"));
    }

    @Test
    @DisplayName("tableau de bord : indicateurs et statuts en français")
    void dashboardFormatting() {
        when(dashboardStatsService.getStats("chef@pgdi.test")).thenReturn(new DashboardStatsDTO("CHEF_DEPARTEMENT",
                List.of(new DashboardKpiDTO("pending", "Stages à valider", "3", "depuis 7 jours", "warning", "/stages")),
                Map.of(), Map.of("PENDING_VALIDATION", 3L), 12, List.of(), LocalDateTime.of(2026, 12, 8, 9, 0)));

        String text = toolbox.dashboard(Map.of(), "chef@pgdi.test");

        assertTrue(text.contains("- Stages à valider : 3 (depuis 7 jours)"));
        assertTrue(text.contains("en attente de validation 3"));
        assertTrue(text.contains("Étudiants qui suivent des offres : 12"));
    }

    @Test
    @DisplayName("offres : au plus 8 offres, textes externes neutralisés")
    void jobOffersAreLimitedAndCleaned() {
        List<JobOfferDto> offers = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) {
            offers.add(JobOfferDto.builder().title("Dev <b>Java</b> " + i).company("ACME").location("Oujda")
                    .url("https://exemple.ma/" + i).postedDate("2026-12-0" + (i % 9 + 1)).build());
        }
        when(jobOfferService.searchOffers("java", "Oujda")).thenReturn(offers);

        String text = toolbox.jobOffers(Map.of("motCle", "java", "ville", "Oujda"), "etu@pgdi.test");

        assertEquals(8, text.lines().count());
        assertFalse(text.contains("<b>"));
    }

    @Test
    @DisplayName("arguments tolérants : date et statut invalides ignorés")
    void tolerantArguments() {
        assertEquals(LocalDate.of(2026, 12, 9), AssistantToolbox.parseDate("2026-12-09"));
        assertNull(AssistantToolbox.parseDate("mercredi"));
        assertEquals(InternshipStatus.VALIDATED, AssistantToolbox.enumValue(InternshipStatus.class, "validated"));
        assertNull(AssistantToolbox.enumValue(InternshipStatus.class, "INCONNU"));
        assertEquals("", AssistantToolbox.text(Map.of(), "absent"));
    }

    @Test
    @DisplayName("stages du département filtrés par statut")
    void departmentInternshipsFilter() {
        when(internshipService.getInternships(InternshipStatus.PENDING_VALIDATION)).thenReturn(List.of());
        assertEquals("Aucun stage trouvé.", toolbox.departmentInternships(Map.of("statut", "PENDING_VALIDATION"), "chef@pgdi.test"));
        verify(internshipService).getInternships(InternshipStatus.PENDING_VALIDATION);
    }
}
