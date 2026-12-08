package ma.ump.deptinfo.backend.controllers;

import jakarta.servlet.Filter;
import ma.ump.deptinfo.backend.exceptions.GlobalExceptionHandler;
import ma.ump.deptinfo.backend.security.JwtAuthenticationFilter;
import ma.ump.deptinfo.backend.security.JwtService;
import ma.ump.deptinfo.backend.security.SecurityConfig;
import ma.ump.deptinfo.backend.services.DefenseDocumentService;
import ma.ump.deptinfo.backend.services.DefenseService;
import ma.ump.deptinfo.backend.services.DepartmentCsvExportService;
import org.junit.jupiter.api.BeforeEach;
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

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({DepartmentExportController.class, DefenseController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=PGDI-test-only-secret-key-for-jwt-controller-tests-2026")
class DepartmentExportsSecurityTest {
    @Autowired private WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") private Filter securityFilterChain;
    @Autowired private JwtService jwtService;
    @MockitoBean private UserDetailsService userDetailsService;
    @MockitoBean private DepartmentCsvExportService exportService;
    @MockitoBean private DefenseService defenseService;
    @MockitoBean private DefenseDocumentService documentService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    private String token(String role) {
        String email = role.toLowerCase() + "@pgdi.test";
        when(userDetailsService.loadUserByUsername(email)).thenReturn(
                User.withUsername(email).password("test-password").roles(role).build());
        return "Bearer " + jwtService.generateToken(email, role);
    }

    @Test
    void exportsRejectAnonymousStudentsAndTeachers() throws Exception {
        mockMvc.perform(get("/api/exports/students")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/exports/students").header("Authorization", token("ETUDIANT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/internships/9/defense/export/pv").header("Authorization", token("ENSEIGNANT")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(exportService, documentService);
    }

    @Test
    void adminsAndDepartmentHeadsCanDownloadProtectedExports() throws Exception {
        byte[] csv = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] pdf = "%PDF-1.4".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        when(exportService.students(null, null)).thenReturn(csv);
        when(documentService.pv(9L)).thenReturn(pdf);

        for (String role : new String[]{"ADMIN", "CHEF_DEPARTEMENT"}) {
            mockMvc.perform(get("/api/exports/students").header("Authorization", token(role)))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8)))
                    .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                    .andExpect(content().bytes(csv));
            mockMvc.perform(get("/api/internships/9/defense/export/pv").header("Authorization", token(role)))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                    .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                    .andExpect(content().bytes(pdf));
        }
    }
}
