package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.DefenseRequestDTO;
import ma.ump.deptinfo.backend.dtos.DefenseResponseDTO;
import ma.ump.deptinfo.backend.dtos.DefenseResultDTO;
import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ConflictException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

// PGDI2026-100 (US58/US59) : planification des soutenances PFE, note finale, consultation
@ExtendWith(MockitoExtension.class)
class DefenseServiceTest {

    @Mock
    private DefenseRepository defenseRepository;
    @Mock
    private DefenseJuryMemberRepository juryRepository;
    @Mock
    private InternshipRepository internshipRepository;
    @Mock
    private InternshipSupervisorRepository supervisorRepository;
    @Mock
    private TeacherRepository teacherRepository;
    @Mock
    private SalleRepository salleRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private DefenseService defenseService;

    private Internship internship;
    private Teacher supervisorTeacher;
    private InternshipSupervisor supervisorLink;
    private Teacher teacher8;
    private Teacher teacher9;
    private Salle salle;
    private DefenseRequestDTO request;

    private static User user(long id, Role role, boolean enabled) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setFirstName("Prenom" + id);
        u.setLastName("Nom" + id);
        u.setRole(role);
        u.setEnabled(enabled);
        return u;
    }

    private static Teacher teacher(long id, User user) {
        Teacher t = new Teacher();
        ReflectionTestUtils.setField(t, "id", id);
        t.setUser(user);
        return t;
    }

    private static DefenseRequestDTO.JuryMemberRequest member(long teacherId, JuryRole role) {
        DefenseRequestDTO.JuryMemberRequest m = new DefenseRequestDTO.JuryMemberRequest();
        m.setTeacherId(teacherId);
        m.setRole(role);
        return m;
    }

    @BeforeEach
    void setUp() {
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 1L);
        student.setStudentNumber("ETU2026-001");
        student.setUser(user(10L, Role.ETUDIANT, true));

        internship = new Internship();
        ReflectionTestUtils.setField(internship, "id", 5L);
        internship.setStudent(student);
        internship.setInternshipType(InternshipType.PFE);
        internship.setStatus(InternshipStatus.IN_PROGRESS);

        supervisorTeacher = teacher(7L, user(70L, Role.ENSEIGNANT, true));
        supervisorLink = new InternshipSupervisor(internship, supervisorTeacher, SupervisorRole.MAIN);
        teacher8 = teacher(8L, user(80L, Role.ENSEIGNANT, true));
        teacher9 = teacher(9L, user(90L, Role.ENSEIGNANT, true));

        salle = new Salle();
        ReflectionTestUtils.setField(salle, "id", 3L);
        salle.setName("Amphi A");
        salle.setActive(true);

        request = new DefenseRequestDTO();
        request.setDefenseDate(LocalDate.now().plusDays(7));
        request.setStartTime(LocalTime.of(10, 0));
        request.setEndTime(LocalTime.of(11, 0));
        request.setMode(DefenseMode.ONSITE);
        request.setSalleId(3L);
        request.setJury(List.of(member(8L, JuryRole.PRESIDENT), member(9L, JuryRole.EXAMINER)));
    }

    /** Stubs communs pour arriver jusqu'au contrôle de la salle et du jury. */
    private void stubUpToRoom() {
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(supervisorRepository.findFirstByInternshipIdAndSupervisorRole(5L, SupervisorRole.MAIN))
                .thenReturn(Optional.of(supervisorLink));
        when(defenseRepository.findByInternshipId(5L)).thenReturn(Optional.empty());
    }

    private Defense plannedDefense(LocalDate date) {
        Defense d = new Defense();
        ReflectionTestUtils.setField(d, "id", 50L);
        d.setInternship(internship);
        d.plan(date, LocalTime.of(10, 0), LocalTime.of(11, 0), DefenseMode.ONSITE, salle, null);
        return d;
    }

    // ---------- schedule ----------

    @Test
    @DisplayName("schedule : planifie la soutenance et ajoute l'encadrant au jury automatiquement")
    void schedule_ok() {
        stubUpToRoom();
        when(salleRepository.findById(3L)).thenReturn(Optional.of(salle));
        when(teacherRepository.findById(8L)).thenReturn(Optional.of(teacher8));
        when(teacherRepository.findById(9L)).thenReturn(Optional.of(teacher9));
        when(defenseRepository.save(any(Defense.class))).thenAnswer(inv -> {
            Defense d = inv.getArgument(0);
            ReflectionTestUtils.setField(d, "id", 50L);
            return d;
        });

        DefenseResponseDTO result = defenseService.schedule(5L, request);

        assertEquals(DefenseStatus.PLANNED, result.getStatus());
        assertEquals(3L, result.getSalleId());
        assertEquals("Amphi A", result.getSalleName());
        ArgumentCaptor<DefenseJuryMember> captor = ArgumentCaptor.forClass(DefenseJuryMember.class);
        verify(juryRepository, times(3)).save(captor.capture());
        assertTrue(captor.getAllValues().stream().anyMatch(m ->
                m.getJuryRole() == JuryRole.SUPERVISOR && m.getTeacher().getId().equals(7L)));
        assertTrue(captor.getAllValues().stream().anyMatch(m ->
                m.getJuryRole() == JuryRole.PRESIDENT && m.getTeacher().getId().equals(8L)));
        verify(juryRepository).deleteByDefenseId(50L);
        // PGDI2026-106 : l'étudiant et le jury sont notifiés
        verify(notificationService).defensePlanned(any(Defense.class), any());
    }

    @Test
    @DisplayName("schedule : un stage qui n'est pas un PFE -> 400")
    void schedule_notPfe() {
        internship.setInternshipType(InternshipType.INTERNSHIP);
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));
    }

    @Test
    @DisplayName("schedule : PFE pas encore en cours (sans encadrant) -> 409")
    void schedule_notInProgress() {
        internship.setStatus(InternshipStatus.VALIDATED);
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        assertThrows(ConflictException.class, () -> defenseService.schedule(5L, request));
        verify(defenseRepository, never()).save(any());
    }

    @Test
    @DisplayName("schedule : stage introuvable -> 404")
    void schedule_internshipNotFound() {
        when(internshipRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> defenseService.schedule(99L, request));
    }

    @Test
    @DisplayName("schedule : soutenance déjà soutenue -> 409")
    void schedule_alreadyDone() {
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(supervisorRepository.findFirstByInternshipIdAndSupervisorRole(5L, SupervisorRole.MAIN))
                .thenReturn(Optional.of(supervisorLink));
        Defense done = plannedDefense(LocalDate.now());
        done.recordResult(new BigDecimal("15.00"));
        when(defenseRepository.findByInternshipId(5L)).thenReturn(Optional.of(done));

        assertThrows(ConflictException.class, () -> defenseService.schedule(5L, request));
    }

    @Test
    @DisplayName("schedule : date dans le passé ou fin avant le début -> 400")
    void schedule_invalidDates() {
        stubUpToRoom();
        request.setDefenseDate(LocalDate.now().minusDays(1));
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));

        request.setDefenseDate(LocalDate.now().plusDays(1));
        request.setEndTime(LocalTime.of(9, 0));
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));
    }

    @Test
    @DisplayName("schedule : salle obligatoire en présentiel, lien obligatoire en ligne -> 400")
    void schedule_roomOrLinkRequired() {
        stubUpToRoom();
        request.setSalleId(null);
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));

        request.setMode(DefenseMode.ONLINE);
        request.setMeetingLink("  ");
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));
    }

    @Test
    @DisplayName("schedule : salle hors service -> 400")
    void schedule_inactiveRoom() {
        stubUpToRoom();
        salle.setActive(false);
        when(salleRepository.findById(3L)).thenReturn(Optional.of(salle));
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));
    }

    @Test
    @DisplayName("schedule : salle déjà réservée au même créneau -> 409")
    void schedule_roomConflict() {
        stubUpToRoom();
        when(salleRepository.findById(3L)).thenReturn(Optional.of(salle));
        when(defenseRepository.existsRoomConflict(eq(3L), any(LocalDate.class), any(LocalTime.class),
                any(LocalTime.class), eq(5L))).thenReturn(true);
        assertThrows(ConflictException.class, () -> defenseService.schedule(5L, request));
        verify(defenseRepository, never()).save(any());
    }

    @Test
    @DisplayName("schedule : soutenance en ligne avec lien -> pas de salle")
    void schedule_online_ok() {
        stubUpToRoom();
        request.setMode(DefenseMode.ONLINE);
        request.setSalleId(null);
        request.setMeetingLink("https://meet.example.com/pfe");
        when(teacherRepository.findById(8L)).thenReturn(Optional.of(teacher8));
        when(teacherRepository.findById(9L)).thenReturn(Optional.of(teacher9));
        when(defenseRepository.save(any(Defense.class))).thenAnswer(inv -> {
            Defense d = inv.getArgument(0);
            ReflectionTestUtils.setField(d, "id", 50L);
            return d;
        });

        DefenseResponseDTO result = defenseService.schedule(5L, request);

        assertEquals(DefenseMode.ONLINE, result.getMode());
        assertEquals("https://meet.example.com/pfe", result.getMeetingLink());
        assertNull(result.getSalleId());
        verifyNoInteractions(salleRepository);
    }

    @Test
    @DisplayName("schedule : jury trop petit, rôle encadrant interdit, encadrant choisi deux fois -> 400")
    void schedule_juryRules() {
        stubUpToRoom();
        when(salleRepository.findById(3L)).thenReturn(Optional.of(salle));

        request.setJury(List.of(member(8L, JuryRole.PRESIDENT)));
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));

        request.setJury(List.of(member(8L, JuryRole.SUPERVISOR), member(9L, JuryRole.EXAMINER)));
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));

        request.setJury(List.of(member(7L, JuryRole.PRESIDENT), member(9L, JuryRole.EXAMINER)));
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));
    }

    @Test
    @DisplayName("schedule : le jury doit avoir exactement un président -> 400")
    void schedule_exactlyOnePresident() {
        stubUpToRoom();
        when(salleRepository.findById(3L)).thenReturn(Optional.of(salle));
        when(teacherRepository.findById(8L)).thenReturn(Optional.of(teacher8));
        when(teacherRepository.findById(9L)).thenReturn(Optional.of(teacher9));

        request.setJury(List.of(member(8L, JuryRole.EXAMINER), member(9L, JuryRole.RAPPORTEUR)));
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));

        request.setJury(List.of(member(8L, JuryRole.PRESIDENT), member(9L, JuryRole.PRESIDENT)));
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));
        verify(defenseRepository, never()).save(any());
    }

    @Test
    @DisplayName("schedule : membre du jury désactivé ou qui n'est pas enseignant -> 400")
    void schedule_juryMemberNotActiveTeacher() {
        stubUpToRoom();
        when(salleRepository.findById(3L)).thenReturn(Optional.of(salle));
        teacher8.getUser().setEnabled(false);
        when(teacherRepository.findById(8L)).thenReturn(Optional.of(teacher8));

        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));
    }

    @Test
    @DisplayName("schedule : lien de visioconférence invalide (hors http/https) -> 400")
    void schedule_invalidMeetingLink() {
        stubUpToRoom();
        request.setMode(DefenseMode.ONLINE);
        request.setSalleId(null);

        request.setMeetingLink("javascript:alert(1)");
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));

        request.setMeetingLink("https://");
        assertThrows(BadRequestException.class, () -> defenseService.schedule(5L, request));
        verify(defenseRepository, never()).save(any());
    }

    @Test
    @DisplayName("schedule : encadrant déjà pris sur ce créneau -> 409")
    void schedule_supervisorConflict() {
        stubUpToRoom();
        when(salleRepository.findById(3L)).thenReturn(Optional.of(salle));
        when(teacherRepository.findById(8L)).thenReturn(Optional.of(teacher8));
        when(teacherRepository.findById(9L)).thenReturn(Optional.of(teacher9));
        when(juryRepository.existsTeacherConflict(eq(7L), any(LocalDate.class), any(LocalTime.class),
                any(LocalTime.class), eq(5L))).thenReturn(true);

        assertThrows(ConflictException.class, () -> defenseService.schedule(5L, request));
        verify(defenseRepository, never()).save(any());
    }

    @Test
    @DisplayName("schedule : membre du jury déjà pris sur ce créneau -> 409")
    void schedule_juryConflict() {
        stubUpToRoom();
        when(salleRepository.findById(3L)).thenReturn(Optional.of(salle));
        when(teacherRepository.findById(8L)).thenReturn(Optional.of(teacher8));
        when(teacherRepository.findById(9L)).thenReturn(Optional.of(teacher9));
        when(juryRepository.existsTeacherConflict(eq(7L), any(LocalDate.class), any(LocalTime.class),
                any(LocalTime.class), eq(5L))).thenReturn(false);
        when(juryRepository.existsTeacherConflict(eq(8L), any(LocalDate.class), any(LocalTime.class),
                any(LocalTime.class), eq(5L))).thenReturn(true);

        assertThrows(ConflictException.class, () -> defenseService.schedule(5L, request));
        verify(defenseRepository, never()).save(any());
    }

    @Test
    @DisplayName("findInternshipsAsJury : inclut les soutenances actives et ignore les annulées")
    void findInternshipsAsJury_excludesCancelled() {
        Defense planned = plannedDefense(LocalDate.now().plusDays(4));
        Internship cancelledInternship = new Internship();
        ReflectionTestUtils.setField(cancelledInternship, "id", 6L);
        Defense cancelled = new Defense();
        cancelled.setInternship(cancelledInternship);
        cancelled.cancel();

        when(juryRepository.findByTeacherId(8L)).thenReturn(List.of(
                new DefenseJuryMember(planned, teacher8, JuryRole.PRESIDENT),
                new DefenseJuryMember(cancelled, teacher8, JuryRole.EXAMINER)));

        List<Internship> result = defenseService.findInternshipsAsJury(8L);

        assertEquals(1, result.size());
        assertEquals(5L, result.get(0).getId());
    }

    // ---------- recordResult ----------

    @Test
    @DisplayName("recordResult : note enregistrée, soutenance DONE, mention calculée, PFE COMPLETED")
    void recordResult_ok() {
        Defense defense = plannedDefense(LocalDate.now());
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(defenseRepository.findByInternshipId(5L)).thenReturn(Optional.of(defense));
        when(defenseRepository.save(any(Defense.class))).thenAnswer(inv -> inv.getArgument(0));
        DefenseResultDTO dto = new DefenseResultDTO();
        dto.setFinalScore(new BigDecimal("15.5"));

        DefenseResponseDTO result = defenseService.recordResult(5L, dto);

        assertEquals(DefenseStatus.DONE, result.getStatus());
        assertEquals(0, new BigDecimal("15.50").compareTo(result.getFinalScore()));
        assertEquals("Bien", result.getMention());
        assertEquals(InternshipStatus.COMPLETED, internship.getStatus());
        verify(internshipRepository).save(internship);
    }

    @Test
    @DisplayName("recordResult : note avant le jour de la soutenance -> 409")
    void recordResult_beforeDefenseDay() {
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(defenseRepository.findByInternshipId(5L))
                .thenReturn(Optional.of(plannedDefense(LocalDate.now().plusDays(3))));
        DefenseResultDTO dto = new DefenseResultDTO();
        dto.setFinalScore(new BigDecimal("14"));

        assertThrows(ConflictException.class, () -> defenseService.recordResult(5L, dto));
        assertEquals(InternshipStatus.IN_PROGRESS, internship.getStatus());
    }

    @Test
    @DisplayName("recordResult : soutenance annulée -> 409, aucune soutenance -> 404")
    void recordResult_wrongState() {
        Defense cancelled = plannedDefense(LocalDate.now());
        cancelled.cancel();
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(defenseRepository.findByInternshipId(5L)).thenReturn(Optional.of(cancelled));
        DefenseResultDTO dto = new DefenseResultDTO();
        dto.setFinalScore(new BigDecimal("14"));
        assertThrows(ConflictException.class, () -> defenseService.recordResult(5L, dto));

        when(defenseRepository.findByInternshipId(5L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> defenseService.recordResult(5L, dto));
    }

    @Test
    @DisplayName("mention : seuils 10 / 12 / 14 / 16")
    void mentionThresholds() {
        assertEquals("Insuffisant", Defense.mentionFor(new BigDecimal("9.99")));
        assertEquals("Passable", Defense.mentionFor(new BigDecimal("10")));
        assertEquals("Assez bien", Defense.mentionFor(new BigDecimal("12")));
        assertEquals("Bien", Defense.mentionFor(new BigDecimal("14")));
        assertEquals("Très bien", Defense.mentionFor(new BigDecimal("16")));
    }

    // ---------- cancel ----------

    @Test
    @DisplayName("cancel : soutenance planifiée annulée, PFE toujours en cours")
    void cancel_ok() {
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(defenseRepository.findByInternshipId(5L)).thenReturn(Optional.of(plannedDefense(LocalDate.now())));
        when(defenseRepository.save(any(Defense.class))).thenAnswer(inv -> inv.getArgument(0));

        DefenseResponseDTO result = defenseService.cancel(5L);

        assertEquals(DefenseStatus.CANCELLED, result.getStatus());
        assertEquals(InternshipStatus.IN_PROGRESS, internship.getStatus());
        verify(notificationService).defenseCancelled(any(Defense.class), any());
    }

    @Test
    @DisplayName("cancel : soutenance déjà soutenue -> 409")
    void cancel_alreadyDone() {
        Defense done = plannedDefense(LocalDate.now());
        done.recordResult(new BigDecimal("12"));
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(defenseRepository.findByInternshipId(5L)).thenReturn(Optional.of(done));
        assertThrows(ConflictException.class, () -> defenseService.cancel(5L));
        verifyNoInteractions(notificationService);
    }

    // ---------- consultation ----------

    @Test
    @DisplayName("getDefense : le propriétaire, le département et l'encadrant peuvent consulter")
    void getDefense_allowed() {
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(defenseRepository.findByInternshipId(5L)).thenReturn(Optional.of(plannedDefense(LocalDate.now())));
        when(userRepository.findByEmail("fatima@etu.test")).thenReturn(Optional.of(internship.getStudent().getUser()));
        when(userRepository.findByEmail("chef@pgdi.test")).thenReturn(Optional.of(user(20L, Role.CHEF_DEPARTEMENT, true)));
        when(userRepository.findByEmail("enc@pgdi.test")).thenReturn(Optional.of(supervisorTeacher.getUser()));
        when(supervisorRepository.findFirstByInternshipIdAndSupervisorRole(5L, SupervisorRole.MAIN))
                .thenReturn(Optional.of(supervisorLink));

        assertNotNull(defenseService.getDefense(5L, "fatima@etu.test"));
        assertNotNull(defenseService.getDefense(5L, "chef@pgdi.test"));
        assertNotNull(defenseService.getDefense(5L, "enc@pgdi.test"));
    }

    @Test
    @DisplayName("getDefense : un autre étudiant ou un autre enseignant -> accès refusé")
    void getDefense_denied() {
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(defenseRepository.findByInternshipId(5L)).thenReturn(Optional.of(plannedDefense(LocalDate.now())));
        when(userRepository.findByEmail("autre@etu.test")).thenReturn(Optional.of(user(11L, Role.ETUDIANT, true)));
        when(userRepository.findByEmail("prof@pgdi.test")).thenReturn(Optional.of(user(99L, Role.ENSEIGNANT, true)));
        when(supervisorRepository.findFirstByInternshipIdAndSupervisorRole(5L, SupervisorRole.MAIN))
                .thenReturn(Optional.of(supervisorLink));

        assertThrows(AccessDeniedException.class, () -> defenseService.getDefense(5L, "autre@etu.test"));
        assertThrows(AccessDeniedException.class, () -> defenseService.getDefense(5L, "prof@pgdi.test"));
    }

    @Test
    @DisplayName("getDefense : aucune soutenance -> 404")
    void getDefense_notFound() {
        when(internshipRepository.findById(5L)).thenReturn(Optional.of(internship));
        when(defenseRepository.findByInternshipId(5L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> defenseService.getDefense(5L, "x@y.z"));
    }
}
