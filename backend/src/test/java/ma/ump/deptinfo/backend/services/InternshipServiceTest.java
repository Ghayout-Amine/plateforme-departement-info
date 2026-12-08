package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.InternshipRequestDTO;
import ma.ump.deptinfo.backend.dtos.InternshipResponseDTO;
import ma.ump.deptinfo.backend.dtos.InternshipValidationDTO;
import ma.ump.deptinfo.backend.dtos.SupervisorAssignmentDTO;
import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ConflictException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.InternshipRepository;
import ma.ump.deptinfo.backend.repositories.InternshipSupervisorRepository;
import ma.ump.deptinfo.backend.repositories.TeacherRepository;
import ma.ump.deptinfo.backend.repositories.StudentRepository;
import ma.ump.deptinfo.backend.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

// PGDI2026-80 (US66/US21) : déclaration et validation des conventions de stage
@ExtendWith(MockitoExtension.class)
class InternshipServiceTest {

    @Mock
    private InternshipRepository internshipRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AgreementStorageService storage;
    @Mock
    private TeacherRepository teacherRepository;
    @Mock
    private InternshipSupervisorRepository supervisorRepository;
    @Mock
    private DefenseService defenseService;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private InternshipService internshipService;

    private Student student;
    private User studentUser;
    private User chef;
    private InternshipRequestDTO dto;
    private MockMultipartFile pdf;

    @BeforeEach
    void setUp() {
        studentUser = new User();
        ReflectionTestUtils.setField(studentUser, "id", 10L);
        studentUser.setFirstName("Fatima");
        studentUser.setLastName("Benali");
        studentUser.setRole(Role.ETUDIANT);

        student = new Student();
        ReflectionTestUtils.setField(student, "id", 1L);
        student.setStudentNumber("ETU2026-001");
        student.setUser(studentUser);

        chef = new User();
        ReflectionTestUtils.setField(chef, "id", 20L);
        chef.setRole(Role.CHEF_DEPARTEMENT);

        dto = new InternshipRequestDTO();
        dto.setSubject("Plateforme de gestion de stocks");
        dto.setInternshipType(InternshipType.PFE);
        dto.setCompanyName("TechMaroc");
        dto.setCompanyCountry("ma");
        dto.setStartDate(LocalDate.of(2027, 2, 1));
        dto.setEndDate(LocalDate.of(2027, 6, 30));

        pdf = new MockMultipartFile("file", "convention.pdf", "application/pdf", "%PDF-1.4 test".getBytes());
    }

    private Internship pendingInternship() {
        Internship i = new Internship();
        ReflectionTestUtils.setField(i, "id", 5L);
        i.setStudent(student);
        i.setSubject("Sujet");
        i.setCompanyName("TechMaroc");
        i.setStartDate(LocalDate.of(2027, 2, 1));
        i.setEndDate(LocalDate.of(2027, 6, 30));
        i.setAgreementFilePath("2b1f4c0e-4c3a-4a55-9d0e-1a2b3c4d5e6f.pdf");
        return i;
    }

    private InternshipValidationDTO decision(boolean approved, String comment) {
        InternshipValidationDTO v = new InternshipValidationDTO();
        v.setApproved(approved);
        v.setComment(comment);
        return v;
    }

    @Test
    @DisplayName("declare : enregistre le stage en attente de validation avec la convention")
    void declare_ok() throws IOException {
        when(studentRepository.findByUserEmail("fatima@etu.test")).thenReturn(Optional.of(student));
        when(internshipRepository.existsByStudentIdAndInternshipTypeAndStatusIn(eq(1L), eq(InternshipType.PFE), anyCollection()))
                .thenReturn(false);
        when(storage.store(pdf)).thenReturn("2b1f4c0e-4c3a-4a55-9d0e-1a2b3c4d5e6f.pdf");
        when(internshipRepository.save(any(Internship.class))).thenAnswer(inv -> inv.getArgument(0));

        InternshipResponseDTO result = internshipService.declare("fatima@etu.test", dto, pdf);

        assertEquals(InternshipStatus.PENDING_VALIDATION, result.getStatus());
        assertEquals("MA", result.getCompanyCountry());
        assertEquals("Fatima Benali", result.getStudentName());
        assertEquals("ETU2026-001", result.getStudentNumber());
    }

    @Test
    @DisplayName("declare : refuse une date de fin avant la date de début")
    void declare_datesInvalides() throws IOException {
        when(studentRepository.findByUserEmail("fatima@etu.test")).thenReturn(Optional.of(student));
        dto.setEndDate(dto.getStartDate().minusDays(1));

        assertThrows(BadRequestException.class, () -> internshipService.declare("fatima@etu.test", dto, pdf));
        verify(storage, never()).store(any());
        verify(internshipRepository, never()).save(any());
    }

    @Test
    @DisplayName("declare : refuse un deuxième dossier actif du même type (409)")
    void declare_doublon() throws IOException {
        when(studentRepository.findByUserEmail("fatima@etu.test")).thenReturn(Optional.of(student));
        when(internshipRepository.existsByStudentIdAndInternshipTypeAndStatusIn(eq(1L), eq(InternshipType.PFE), anyCollection()))
                .thenReturn(true);

        assertThrows(ConflictException.class, () -> internshipService.declare("fatima@etu.test", dto, pdf));
        verify(storage, never()).store(any());
    }

    @Test
    @DisplayName("declare : compte sans profil étudiant -> introuvable")
    void declare_sansProfilEtudiant() throws IOException {
        when(studentRepository.findByUserEmail("admin@pgdi.test")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> internshipService.declare("admin@pgdi.test", dto, pdf));
    }

    @Test
    @DisplayName("declare : supprime le fichier si l'enregistrement en base échoue")
    void declare_nettoieLeFichierSiEchec() throws IOException {
        when(studentRepository.findByUserEmail("fatima@etu.test")).thenReturn(Optional.of(student));
        when(internshipRepository.existsByStudentIdAndInternshipTypeAndStatusIn(any(), any(), anyCollection()))
                .thenReturn(false);
        when(storage.store(pdf)).thenReturn("2b1f4c0e-4c3a-4a55-9d0e-1a2b3c4d5e6f.pdf");
        when(internshipRepository.save(any(Internship.class))).thenThrow(new IllegalStateException("base indisponible"));

        assertThrows(IllegalStateException.class, () -> internshipService.declare("fatima@etu.test", dto, pdf));
        verify(storage).deleteQuietly("2b1f4c0e-4c3a-4a55-9d0e-1a2b3c4d5e6f.pdf");
    }

    @Test
    @DisplayName("validate : le département valide une convention en attente")
    void validate_approuve() {
        Internship internship = pendingInternship();
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(userRepository.findByEmail("chef@pgdi.test")).thenReturn(Optional.of(chef));
        when(internshipRepository.save(any(Internship.class))).thenAnswer(inv -> inv.getArgument(0));

        InternshipResponseDTO result = internshipService.validate(5L, decision(true, null), "chef@pgdi.test");

        assertEquals(InternshipStatus.VALIDATED, result.getStatus());
        assertNotNull(result.getValidatedAt());
        assertSame(chef, internship.getValidatedBy());
        // PGDI2026-106 : l'étudiant est notifié de la décision
        verify(notificationService).agreementDecided(internship);
    }

    @Test
    @DisplayName("validate : un refus exige un motif (400)")
    void validate_refusSansMotif() {
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(pendingInternship()));

        assertThrows(BadRequestException.class,
                () -> internshipService.validate(5L, decision(false, "  "), "chef@pgdi.test"));
        verify(internshipRepository, never()).save(any());
    }

    @Test
    @DisplayName("validate : refus avec motif")
    void validate_refusAvecMotif() {
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(pendingInternship()));
        when(userRepository.findByEmail("chef@pgdi.test")).thenReturn(Optional.of(chef));
        when(internshipRepository.save(any(Internship.class))).thenAnswer(inv -> inv.getArgument(0));

        InternshipResponseDTO result = internshipService.validate(5L, decision(false, "Dates incohérentes"), "chef@pgdi.test");

        assertEquals(InternshipStatus.REJECTED, result.getStatus());
        assertEquals("Dates incohérentes", result.getValidationComment());
        verify(notificationService).agreementDecided(any(Internship.class));
    }

    @Test
    @DisplayName("validate : un dossier déjà traité ne peut plus être modifié (409)")
    void validate_dejaTraite() {
        Internship internship = pendingInternship();
        internship.setStatus(InternshipStatus.VALIDATED);
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));

        assertThrows(ConflictException.class,
                () -> internshipService.validate(5L, decision(true, null), "chef@pgdi.test"));
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("getAgreement : le propriétaire peut lire sa convention")
    void getAgreement_proprietaire() throws IOException {
        Internship internship = pendingInternship();
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(userRepository.findByEmail("fatima@etu.test")).thenReturn(Optional.of(studentUser));
        when(storage.load(internship.getAgreementFilePath())).thenReturn("%PDF-".getBytes());

        assertArrayEquals("%PDF-".getBytes(), internshipService.getAgreement(5L, "fatima@etu.test"));
    }

    @Test
    @DisplayName("getAgreement : un autre étudiant n'a pas accès (403)")
    void getAgreement_autreEtudiant() throws IOException {
        User autre = new User();
        ReflectionTestUtils.setField(autre, "id", 99L);
        autre.setRole(Role.ETUDIANT);
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(pendingInternship()));
        when(userRepository.findByEmail("autre@etu.test")).thenReturn(Optional.of(autre));

        assertThrows(AccessDeniedException.class, () -> internshipService.getAgreement(5L, "autre@etu.test"));
        verify(storage, never()).load(any());
    }

    @Test
    @DisplayName("getAgreement : le département peut lire toutes les conventions")
    void getAgreement_departement() throws IOException {
        Internship internship = pendingInternship();
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(userRepository.findByEmail("chef@pgdi.test")).thenReturn(Optional.of(chef));
        when(storage.load(internship.getAgreementFilePath())).thenReturn(new byte[]{1});

        assertEquals(1, internshipService.getAgreement(5L, "chef@pgdi.test").length);
    }

    // ---------- PGDI2026-87 (US51) : affectation de l'encadrant académique ----------

    private Teacher teacherWith(Role role, boolean enabled) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", 30L);
        u.setFirstName("Karim");
        u.setLastName("Alaoui");
        u.setRole(role);
        u.setEnabled(enabled);
        Teacher t = new Teacher();
        ReflectionTestUtils.setField(t, "id", 7L);
        t.setUser(u);
        return t;
    }

    private Internship internshipWithStatus(InternshipStatus status) {
        Internship i = pendingInternship();
        i.setStatus(status);
        return i;
    }

    private SupervisorAssignmentDTO assignment(Long teacherId) {
        SupervisorAssignmentDTO a = new SupervisorAssignmentDTO();
        a.setTeacherId(teacherId);
        return a;
    }

    @Test
    @DisplayName("assignSupervisor : convention validée -> encadrant enregistré et statut IN_PROGRESS")
    void assignSupervisor_ok_passesToInProgress() {
        Internship i = internshipWithStatus(InternshipStatus.VALIDATED);
        Teacher teacher = teacherWith(Role.ENSEIGNANT, true);
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(i));
        when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacher));
        when(supervisorRepository.findFirstByInternshipIdAndSupervisorRole(5L, SupervisorRole.MAIN))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new InternshipSupervisor(i, teacher, SupervisorRole.MAIN)));
        when(internshipRepository.save(any(Internship.class))).thenAnswer(inv -> inv.getArgument(0));

        InternshipResponseDTO result = internshipService.assignSupervisor(5L, assignment(7L));

        assertEquals(InternshipStatus.IN_PROGRESS, result.getStatus());
        assertEquals(7L, result.getSupervisorId());
        assertEquals("Karim Alaoui", result.getSupervisorName());
        verify(supervisorRepository).save(any(InternshipSupervisor.class));
    }

    @Test
    @DisplayName("assignSupervisor : stage déjà en cours -> l'ancien encadrant est remplacé, statut inchangé")
    void assignSupervisor_replacesPreviousSupervisor() {
        Internship i = internshipWithStatus(InternshipStatus.IN_PROGRESS);
        Teacher teacher = teacherWith(Role.ENSEIGNANT, true);
        InternshipSupervisor old = new InternshipSupervisor(i, teacherWith(Role.ENSEIGNANT, true), SupervisorRole.MAIN);
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(i));
        when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacher));
        when(supervisorRepository.findFirstByInternshipIdAndSupervisorRole(5L, SupervisorRole.MAIN))
                .thenReturn(Optional.of(old));
        when(internshipRepository.save(any(Internship.class))).thenAnswer(inv -> inv.getArgument(0));

        InternshipResponseDTO result = internshipService.assignSupervisor(5L, assignment(7L));

        assertEquals(InternshipStatus.IN_PROGRESS, result.getStatus());
        verify(supervisorRepository).delete(old);
        verify(supervisorRepository).save(any(InternshipSupervisor.class));
    }

    @Test
    @DisplayName("assignSupervisor : convention non validée (en attente, refusée...) -> 409")
    void assignSupervisor_notValidated_conflict() {
        for (InternshipStatus status : new InternshipStatus[]{
                InternshipStatus.PENDING_VALIDATION, InternshipStatus.REJECTED,
                InternshipStatus.COMPLETED, InternshipStatus.CANCELLED}) {
            when(internshipRepository.findById(5L)).thenReturn(Optional.of(internshipWithStatus(status)));
            assertThrows(ConflictException.class, () -> internshipService.assignSupervisor(5L, assignment(7L)));
        }
        verify(supervisorRepository, never()).save(any());
    }

    @Test
    @DisplayName("assignSupervisor : stage ou enseignant introuvable -> 404")
    void assignSupervisor_notFound() {
        when(internshipRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> internshipService.assignSupervisor(99L, assignment(7L)));

        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internshipWithStatus(InternshipStatus.VALIDATED)));
        when(teacherRepository.findById(8L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> internshipService.assignSupervisor(5L, assignment(8L)));
    }

    @Test
    @DisplayName("assignSupervisor : compte qui n'est pas un enseignant actif -> 400, statut inchangé")
    void assignSupervisor_invalidTeacherAccount() {
        Internship i = internshipWithStatus(InternshipStatus.VALIDATED);
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(i));

        when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacherWith(Role.ETUDIANT, true)));
        assertThrows(BadRequestException.class, () -> internshipService.assignSupervisor(5L, assignment(7L)));

        when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacherWith(Role.ENSEIGNANT, false)));
        assertThrows(BadRequestException.class, () -> internshipService.assignSupervisor(5L, assignment(7L)));

        assertEquals(InternshipStatus.VALIDATED, i.getStatus());
        verify(supervisorRepository, never()).save(any());
    }

    // ---------- PGDI2026-100 : stages encadrés par l'enseignant connecté ----------

    @Test
    @DisplayName("getSupervisedInternships : les PFE de l'encadrant connecté")
    void getSupervisedInternships_ok() {
        User teacherUser = new User();
        ReflectionTestUtils.setField(teacherUser, "id", 70L);
        teacherUser.setFirstName("Karim");
        teacherUser.setLastName("Alaoui");
        teacherUser.setRole(Role.ENSEIGNANT);
        Teacher teacher = new Teacher();
        ReflectionTestUtils.setField(teacher, "id", 7L);
        teacher.setUser(teacherUser);
        Internship i = pendingInternship();
        i.setStatus(InternshipStatus.IN_PROGRESS);
        when(userRepository.findByEmail("enc@pgdi.test")).thenReturn(Optional.of(teacherUser));
        when(teacherRepository.findByUserId(70L)).thenReturn(Optional.of(teacher));
        when(supervisorRepository.findByTeacherIdAndSupervisorRole(7L, SupervisorRole.MAIN))
                .thenReturn(java.util.List.of(new InternshipSupervisor(i, teacher, SupervisorRole.MAIN)));

        java.util.List<InternshipResponseDTO> result = internshipService.getSupervisedInternships("enc@pgdi.test");

        assertEquals(1, result.size());
        assertEquals(InternshipStatus.IN_PROGRESS, result.get(0).getStatus());
    }

    @Test
    @DisplayName("getSupervisedInternships : les PFE encadrés et jurys sans doublon")
    void getSupervisedInternships_includesJuryAndDeduplicates() {
        User teacherUser = new User();
        ReflectionTestUtils.setField(teacherUser, "id", 70L);
        teacherUser.setFirstName("Karim");
        teacherUser.setLastName("Alaoui");
        teacherUser.setRole(Role.ENSEIGNANT);
        Teacher teacher = new Teacher();
        ReflectionTestUtils.setField(teacher, "id", 7L);
        teacher.setUser(teacherUser);

        Internship supervised = pendingInternship();
        supervised.setStatus(InternshipStatus.IN_PROGRESS);
        ReflectionTestUtils.setField(supervised, "declaredAt", java.time.LocalDateTime.now().minusDays(2));

        Internship juryOnly = pendingInternship();
        ReflectionTestUtils.setField(juryOnly, "id", 6L);
        juryOnly.setStatus(InternshipStatus.IN_PROGRESS);
        ReflectionTestUtils.setField(juryOnly, "declaredAt", java.time.LocalDateTime.now());

        when(userRepository.findByEmail("enc@pgdi.test")).thenReturn(Optional.of(teacherUser));
        when(teacherRepository.findByUserId(70L)).thenReturn(Optional.of(teacher));
        when(supervisorRepository.findByTeacherIdAndSupervisorRole(7L, SupervisorRole.MAIN))
                .thenReturn(java.util.List.of(new InternshipSupervisor(supervised, teacher, SupervisorRole.MAIN)));
        when(defenseService.findInternshipsAsJury(7L))
                .thenReturn(java.util.List.of(supervised, juryOnly));

        java.util.List<InternshipResponseDTO> result = internshipService.getSupervisedInternships("enc@pgdi.test");

        assertEquals(2, result.size());
        assertEquals(6L, result.get(0).getId());
        assertEquals(5L, result.get(1).getId());
    }

    @Test
    @DisplayName("getSupervisedInternships : compte sans profil enseignant -> 404")
    void getSupervisedInternships_noTeacherProfile() {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", 71L);
        when(userRepository.findByEmail("x@pgdi.test")).thenReturn(Optional.of(u));
        when(teacherRepository.findByUserId(71L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> internshipService.getSupervisedInternships("x@pgdi.test"));
    }
}
