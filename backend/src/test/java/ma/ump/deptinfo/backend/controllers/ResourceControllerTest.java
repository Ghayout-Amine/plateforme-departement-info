package ma.ump.deptinfo.backend.controllers;

import jakarta.servlet.Filter;
import ma.ump.deptinfo.backend.dtos.ResourceResponseDTO;
import ma.ump.deptinfo.backend.entities.ResourceType;
import ma.ump.deptinfo.backend.exceptions.GlobalExceptionHandler;
import ma.ump.deptinfo.backend.security.JwtAuthenticationFilter;
import ma.ump.deptinfo.backend.security.JwtService;
import ma.ump.deptinfo.backend.security.SecurityConfig;
import ma.ump.deptinfo.backend.services.ResourceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ResourceController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=PGDI-test-only-secret-key-for-resource-controller-2026")
class ResourceControllerTest {
    private static final String TEACHER = "prof-resource@test.local";
    private static final String STUDENT = "etu-resource@test.local";
    @Autowired private WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") private Filter securityFilterChain;
    @Autowired private JwtService jwtService;
    @MockitoBean private ResourceService service;
    @MockitoBean private UserDetailsService userDetailsService;
    private MockMvc mockMvc;

    @BeforeEach void setUp() { mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build(); }

    private String token(String email, String role) {
        when(userDetailsService.loadUserByUsername(email)).thenReturn(User.withUsername(email).password("x").roles(role).build());
        return "Bearer " + jwtService.generateToken(email, role);
    }

    @Test void resourceApiRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/ressources")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test void studentCanReadButCannotDeposit() throws Exception {
        when(service.list(null, null, STUDENT)).thenReturn(List.of());
        mockMvc.perform(get("/api/ressources").header("Authorization", token(STUDENT, "ETUDIANT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(multipart("/api/ressources")
                        .file(new MockMultipartFile("file", "cours.pdf", "application/pdf", "%PDF-1.7".getBytes()))
                        .param("title", "Cours").param("type", "COURSE").param("moduleId", "1").param("published", "true")
                        .header("Authorization", "Bearer " + jwtService.generateToken(STUDENT, "ETUDIANT")))
                .andExpect(status().isForbidden());
        verify(service).list(null, null, STUDENT);
        verify(service, never()).create(any(), any(), any(), any(), anyBoolean(), any(), any(), any());
    }

    @Test void teacherUploadsMultipartAndReceivesCreatedMetadata() throws Exception {
        ResourceResponseDTO response = new ResourceResponseDTO(7L, "Cours 1", null, ResourceType.COURSE,
                4L, "INF1", "Algorithmique", "cours.pdf", "application/pdf", 12L, null, true,
                true, "Prof Test", LocalDateTime.of(2026, 12, 2, 10, 0));
        when(service.create(eq("Cours 1"), isNull(), eq(ResourceType.COURSE), eq(4L), eq(true),
                any(), isNull(), eq(TEACHER))).thenReturn(response);
        mockMvc.perform(multipart("/api/ressources")
                        .file(new MockMultipartFile("file", "cours.pdf", "application/pdf", "%PDF-1.7".getBytes()))
                        .param("title", "Cours 1").param("type", "COURSE").param("moduleId", "4").param("published", "true")
                        .header("Authorization", token(TEACHER, "ENSEIGNANT")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.moduleCode").value("INF1"));
        verify(service).create(eq("Cours 1"), isNull(), eq(ResourceType.COURSE), eq(4L), eq(true),
                any(), isNull(), eq(TEACHER));
    }
}
