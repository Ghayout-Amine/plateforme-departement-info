package ma.ump.deptinfo.backend.controllers;

import jakarta.servlet.Filter;
import ma.ump.deptinfo.backend.dtos.ApplicationTrackingResponseDTO;
import ma.ump.deptinfo.backend.dtos.DashboardKpiDTO;
import ma.ump.deptinfo.backend.dtos.DashboardStatsDTO;
import ma.ump.deptinfo.backend.dtos.JobOfferDto;
import ma.ump.deptinfo.backend.entities.ApplicationStatus;
import ma.ump.deptinfo.backend.exceptions.GlobalExceptionHandler;
import ma.ump.deptinfo.backend.security.JwtAuthenticationFilter;
import ma.ump.deptinfo.backend.security.JwtService;
import ma.ump.deptinfo.backend.security.SecurityConfig;
import ma.ump.deptinfo.backend.services.ApplicationTrackingService;
import ma.ump.deptinfo.backend.services.DashboardStatsService;
import ma.ump.deptinfo.backend.services.JobOfferService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * PGDI2026-102 : droits d'accès et codes HTTP des nouveaux endpoints
 * (favoris réservés à l'étudiant, aperçu public des offres, /api/dashboard/stats pour tout utilisateur connecté).
 */
@WebMvcTest({ApplicationTrackingController.class, JobOfferController.class, DashboardController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=PGDI-test-only-secret-key-for-jwt-controller-tests-2026")
class ApplicationTrackingControllerTest {

    private static final String STUDENT = "etu@test.local";
    private static final String TEACHER = "prof@test.local";

    @Autowired private WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") private Filter securityFilterChain;
    @Autowired private JwtService jwtService;

    @MockitoBean private ApplicationTrackingService trackingService;
    @MockitoBean private JobOfferService jobOfferService;
    @MockitoBean private DashboardStatsService dashboardStatsService;
    @MockitoBean private UserDetailsService userDetailsService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    private String token(String email, String role) {
        when(userDetailsService.loadUserByUsername(email))
                .thenReturn(User.withUsername(email).password("x").roles(role).build());
        return "Bearer " + jwtService.generateToken(email, role);
    }

    private static ApplicationTrackingResponseDTO tracking(ApplicationStatus status) {
        return new ApplicationTrackingResponseDTO(42L, "Stage PFE Java", "Acme", "Casablanca", "https://ma.jooble.org/desc/1",
                "Jooble", "jooble-1", "Spring Boot", LocalDate.of(2026, 11, 28), status,
                status == ApplicationStatus.TO_REVIEW ? null : LocalDate.of(2026, 12, 1), null, null,
                LocalDateTime.of(2026, 12, 1, 10, 0), LocalDateTime.of(2026, 12, 1, 10, 0));
    }

    private static final String BODY = """
            {"title":"Stage PFE Java","company":"Acme","location":"Casablanca",
             "url":"https://ma.jooble.org/desc/1","source":"Jooble","postedDate":"2026-11-28"}""";

    @Test
    @DisplayName("étudiant : ajout d'une offre → 201, puis la même offre → 200")
    void studentAddsFavorite() throws Exception {
        String t = token(STUDENT, "ETUDIANT");
        when(trackingService.add(eq(STUDENT), any()))
                .thenReturn(new ApplicationTrackingService.AddResult(tracking(ApplicationStatus.TO_REVIEW), true))
                .thenReturn(new ApplicationTrackingService.AddResult(tracking(ApplicationStatus.TO_REVIEW), false));

        mockMvc.perform(post("/api/stages/favoris").header("Authorization", t)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.status").value("TO_REVIEW"));
        mockMvc.perform(post("/api/stages/favoris").header("Authorization", t)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("titre manquant → 400 (validation)")
    void validation() throws Exception {
        mockMvc.perform(post("/api/stages/favoris").header("Authorization", token(STUDENT, "ETUDIANT"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"https://x/1\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(trackingService);
    }

    @Test
    @DisplayName("étudiant : changer l'étape et filtrer la liste")
    void studentUpdatesAndLists() throws Exception {
        String t = token(STUDENT, "ETUDIANT");
        when(trackingService.update(eq(STUDENT), eq(42L), any())).thenReturn(tracking(ApplicationStatus.SENT));
        when(trackingService.getMine(STUDENT, ApplicationStatus.SENT)).thenReturn(List.of(tracking(ApplicationStatus.SENT)));

        mockMvc.perform(patch("/api/stages/favoris/42").header("Authorization", t)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SENT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SENT"))
                .andExpect(jsonPath("$.appliedAt").value("2026-12-01"));
        mockMvc.perform(get("/api/stages/favoris").param("status", "SENT").header("Authorization", t))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(delete("/api/stages/favoris/42").header("Authorization", t))
                .andExpect(status().isNoContent());
        verify(trackingService).delete(STUDENT, 42L);
    }

    @Test
    @DisplayName("enseignant : favoris interdits (403) ; sans connexion : 401")
    void onlyStudents() throws Exception {
        mockMvc.perform(get("/api/stages/favoris").header("Authorization", token(TEACHER, "ENSEIGNANT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/stages/favoris"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(trackingService);
    }

    @Test
    @DisplayName("aperçu des offres : public, sans connexion")
    void publicPreview() throws Exception {
        when(jobOfferService.previewOffers(3)).thenReturn(List.of(JobOfferDto.builder()
                .id("jooble-1").title("Stage PFE Java").company("Acme").location("Casablanca")
                .source("Jooble").postedDate("2026-11-28").build()));

        mockMvc.perform(get("/api/stages/offres-externes/apercu").param("limit", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Stage PFE Java"))
                .andExpect(jsonPath("$[0].url").value(nullValue()));
        // la recherche complète reste réservée aux utilisateurs connectés
        mockMvc.perform(get("/api/stages/offres-externes"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("/api/dashboard/stats : utilisateur connecté uniquement")
    void dashboardStats() throws Exception {
        when(dashboardStatsService.getStats(TEACHER)).thenReturn(new DashboardStatsDTO("ENSEIGNANT",
                List.of(new DashboardKpiDTO("sessions", "Séances cette semaine", "4", "2 encore à venir", "blue", "/emploi-du-temps")),
                Map.of(), Map.of(), 0, List.of(), LocalDateTime.of(2026, 12, 1, 10, 0)));

        mockMvc.perform(get("/api/dashboard/stats").header("Authorization", token(TEACHER, "ENSEIGNANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ENSEIGNANT"))
                .andExpect(jsonPath("$.kpis[0].value").value("4"));
        mockMvc.perform(get("/api/dashboard/stats"))
                .andExpect(status().isUnauthorized());
    }
}
