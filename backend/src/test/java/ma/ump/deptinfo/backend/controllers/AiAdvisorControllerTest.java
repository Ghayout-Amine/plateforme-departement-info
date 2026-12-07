package ma.ump.deptinfo.backend.controllers;

import jakarta.servlet.Filter;
import ma.ump.deptinfo.backend.dtos.ai.AiStatusDTO;
import ma.ump.deptinfo.backend.dtos.ai.ArticleSummaryDTO;
import ma.ump.deptinfo.backend.dtos.ai.ContactReplySuggestionDTO;
import ma.ump.deptinfo.backend.dtos.ai.OfferAnalysisDTO;
import ma.ump.deptinfo.backend.dtos.ai.StaffingSuggestionDTO;
import ma.ump.deptinfo.backend.exceptions.AiRateLimitException;
import ma.ump.deptinfo.backend.exceptions.AiServiceUnavailableException;
import ma.ump.deptinfo.backend.exceptions.GlobalExceptionHandler;
import ma.ump.deptinfo.backend.security.JwtAuthenticationFilter;
import ma.ump.deptinfo.backend.security.JwtService;
import ma.ump.deptinfo.backend.security.SecurityConfig;
import ma.ump.deptinfo.backend.services.ai.AiAdvisorService;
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

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PGDI2026-105 : droits d'accès par rôle JWT et codes HTTP de l'agent IA décisionnel
 * (service IA simulé : aucun appel au fournisseur).
 */
@WebMvcTest(AiAdvisorController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=PGDI-test-only-secret-key-for-jwt-controller-tests-2026")
class AiAdvisorControllerTest {

    private static final String STUDENT = "etu@test.local";
    private static final String CHEF = "chef@test.local";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

    @Autowired private WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") private Filter securityFilterChain;
    @Autowired private JwtService jwtService;

    @MockitoBean private AiAdvisorService advisorService;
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

    private static final String ARTICLE = """
            {"link":"https://dev.to/a","title":"Angular signals","summary":"…","source":"Dev.to"}""";
    private static final String OFFER = """
            {"title":"Stage PFE Java","company":"Atlas","location":"Casablanca","snippet":"Spring Boot","url":"https://jooble.org/1"}""";

    @Test
    @DisplayName("sans jeton : 401 sur toutes les actions IA")
    void anonymousIsRejected() throws Exception {
        mockMvc.perform(get("/api/ai/advisor/status")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/ai/advisor/veille/resume").contentType(MediaType.APPLICATION_JSON).content(ARTICLE))
                .andExpect(status().isUnauthorized());
        verify(advisorService, never()).summarizeArticle(any(), any());
    }

    @Test
    @DisplayName("statut et résumé de veille : tout utilisateur connecté ; corps invalide → 400")
    void summaryForAnyUser() throws Exception {
        when(advisorService.status()).thenReturn(new AiStatusDTO(true, "llama-test", 20, 10));
        when(advisorService.summarizeArticle(eq(STUDENT), any())).thenReturn(new ArticleSummaryDTO(
                "https://dev.to/a", List.of("Un", "Deux", "Trois"), "Utile", "Débutant", List.of("Angular"), "llama-test", false, NOW));
        String student = token(STUDENT, "ETUDIANT");

        mockMvc.perform(get("/api/ai/advisor/status").header("Authorization", student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true));
        mockMvc.perform(post("/api/ai/advisor/veille/resume").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content(ARTICLE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyPoints.length()").value(3));
        mockMvc.perform(post("/api/ai/advisor/veille/resume").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"sans lien\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("réponse aux messages de contact : chef / admin uniquement")
    void contactReservedToManagement() throws Exception {
        when(advisorService.suggestContactReply(CHEF, 42L)).thenReturn(new ContactReplySuggestionDTO(
                42L, "INSCRIPTION", "Inscription & admission", "HAUTE", "Résumé", "Re : Inscription", "Bonjour…",
                "llama-test", false, NOW));

        mockMvc.perform(post("/api/ai/advisor/contact/42/suggestion").header("Authorization", token(STUDENT, "ETUDIANT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/ai/advisor/contact/42/suggestion").header("Authorization", token(CHEF, "CHEF_DEPARTEMENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("INSCRIPTION"))
                .andExpect(jsonPath("$.priority").value("HAUTE"));
    }

    @Test
    @DisplayName("compatibilité d'une offre : étudiant uniquement")
    void offerReservedToStudents() throws Exception {
        when(advisorService.analyzeOffer(eq(STUDENT), any())).thenReturn(new OfferAnalysisDTO(
                74, "Compatible", List.of("Java"), List.of("Docker"), List.of("Projet"), "Madame, Monsieur…",
                List.of("Filière : Génie logiciel"), "llama-test", false, NOW));

        mockMvc.perform(post("/api/ai/advisor/offres/compatibilite").header("Authorization", token(CHEF, "CHEF_DEPARTEMENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(OFFER))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/ai/advisor/offres/compatibilite").header("Authorization", token(STUDENT, "ETUDIANT"))
                        .contentType(MediaType.APPLICATION_JSON).content(OFFER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(74));
    }

    @Test
    @DisplayName("encadrant & jury : admin / chef, avec ou sans créneau ; enseignant → 403")
    void staffingReservedToManagement() throws Exception {
        StaffingSuggestionDTO dto = new StaffingSuggestionDTO(7L,
                new StaffingSuggestionDTO.TeacherPick(1L, "Karim Alami", "Web", "SUPERVISOR", "Spécialiste web", 1, 55),
                false, List.of(), List.of(), false, "Synthèse", List.of(), true, "llama-test", NOW);
        when(advisorService.suggestStaffing(eq("admin@test.local"), eq(7L), any())).thenReturn(dto);
        when(advisorService.suggestStaffing(eq("admin@test.local"), eq(8L), isNull())).thenReturn(dto);
        String admin = token("admin@test.local", "ADMIN");

        mockMvc.perform(post("/api/ai/advisor/stages/7/encadrement").header("Authorization", token("prof@test.local", "ENSEIGNANT"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/ai/advisor/stages/7/encadrement").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"defenseDate\":\"2026-12-15\",\"startTime\":\"09:00\",\"endTime\":\"10:30\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.supervisor.teacherId").value(1));
        mockMvc.perform(post("/api/ai/advisor/stages/8/encadrement").header("Authorization", admin))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("quota dépassé → 429 ; fournisseur IA indisponible → 503, avec message lisible")
    void errorMapping() throws Exception {
        when(advisorService.summarizeArticle(eq(STUDENT), any()))
                .thenThrow(new AiRateLimitException("Limite de 20 demandes IA atteinte. Réessayez dans 4 minutes."))
                .thenThrow(new AiServiceUnavailableException("Service IA temporairement indisponible."));
        String student = token(STUDENT, "ETUDIANT");

        mockMvc.perform(post("/api/ai/advisor/veille/resume").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content(ARTICLE))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("Limite de 20 demandes IA atteinte. Réessayez dans 4 minutes."));
        mockMvc.perform(post("/api/ai/advisor/veille/resume").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content(ARTICLE))
                .andExpect(status().isServiceUnavailable());
    }
}
