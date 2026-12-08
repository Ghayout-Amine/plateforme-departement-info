package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.NotificationPageDTO;
import ma.ump.deptinfo.backend.dtos.NotificationResponseDTO;
import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.NotificationRepository;
import ma.ump.deptinfo.backend.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** PGDI2026-106 : tests unitaires du centre de notifications (aucune base de données). */
@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private NotificationService service;

    private User fatima;
    private User yassine;

    private static User user(Long id, String email, String first, String last) {
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setFirstName(first);
        u.setLastName(last);
        u.setEnabled(true);
        return u;
    }

    @BeforeEach
    void setUp() {
        fatima = user(1L, "fatima@etu.test", "Fatima", "Zahra");
        yassine = user(2L, "yassine@etu.test", "Yassine", "Alami");
    }

    private Notification notif(Long id, User recipient) {
        Notification n = new Notification(recipient, NotificationType.GRADE_PUBLISHED, "Titre", "Message", "/grades");
        ReflectionTestUtils.setField(n, "id", id);
        ReflectionTestUtils.setField(n, "createdAt", LocalDateTime.of(2026, 12, 8, 10, 0));
        return n;
    }

    private List<Notification> savedNotifications() {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, atLeastOnce()).save(captor.capture());
        return captor.getAllValues();
    }

    // ---------- lecture ----------

    @Test
    @DisplayName("getMyNotifications : page de l'utilisateur connecté avec compteur de non lues")
    void getMyNotifications_ok() {
        when(userRepository.findByEmail("fatima@etu.test")).thenReturn(Optional.of(fatima));
        when(notificationRepository.findByRecipientIdOrderByCreatedAtDescIdDesc(eq(1L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(notif(10L, fatima)), PageRequest.of(0, 20), 1));
        when(notificationRepository.countByRecipientIdAndReadAtIsNull(1L)).thenReturn(1L);

        NotificationPageDTO page = service.getMyNotifications("fatima@etu.test", 0, 20);

        assertEquals(1, page.content().size());
        assertEquals(1L, page.unreadCount());
        assertEquals(1L, page.totalElements());
        assertFalse(page.content().get(0).read());
    }

    @Test
    @DisplayName("getMyNotifications : taille de page plafonnée à 50, valeurs négatives corrigées")
    void getMyNotifications_clampsPaging() {
        when(userRepository.findByEmail("fatima@etu.test")).thenReturn(Optional.of(fatima));
        when(notificationRepository.findByRecipientIdOrderByCreatedAtDescIdDesc(eq(1L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.getMyNotifications("fatima@etu.test", -3, 1000);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationRepository).findByRecipientIdOrderByCreatedAtDescIdDesc(eq(1L), captor.capture());
        assertEquals(0, captor.getValue().getPageNumber());
        assertEquals(50, captor.getValue().getPageSize());
    }

    @Test
    @DisplayName("countUnread : compte les notifications non lues du seul utilisateur connecté")
    void countUnread_ok() {
        when(userRepository.findByEmail("fatima@etu.test")).thenReturn(Optional.of(fatima));
        when(notificationRepository.countByRecipientIdAndReadAtIsNull(1L)).thenReturn(4L);

        assertEquals(4L, service.countUnread("fatima@etu.test"));
    }

    @Test
    @DisplayName("markRead : marque lue une de ses notifications")
    void markRead_ok() {
        Notification n = notif(10L, fatima);
        when(userRepository.findByEmail("fatima@etu.test")).thenReturn(Optional.of(fatima));
        when(notificationRepository.findByIdAndRecipientId(10L, 1L)).thenReturn(Optional.of(n));
        when(notificationRepository.save(n)).thenReturn(n);

        NotificationResponseDTO dto = service.markRead(10L, "fatima@etu.test");

        assertTrue(dto.read());
        assertNotNull(n.getReadAt());
    }

    @Test
    @DisplayName("markRead : la notification d'un autre utilisateur est introuvable (404), jamais modifiée")
    void markRead_otherUsersNotification() {
        when(userRepository.findByEmail("yassine@etu.test")).thenReturn(Optional.of(yassine));
        when(notificationRepository.findByIdAndRecipientId(10L, 2L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.markRead(10L, "yassine@etu.test"));
        verify(notificationRepository, never()).save(any());
    }

    @Test
    @DisplayName("markAllRead : ne touche que les notifications du destinataire connecté")
    void markAllRead_ok() {
        when(userRepository.findByEmail("fatima@etu.test")).thenReturn(Optional.of(fatima));
        when(notificationRepository.markAllRead(eq(1L), any(LocalDateTime.class))).thenReturn(3);

        assertEquals(3, service.markAllRead("fatima@etu.test"));
        verify(notificationRepository, never()).markAllRead(eq(2L), any());
    }

    @Test
    @DisplayName("lecture : utilisateur inconnu -> 404")
    void unknownUser() {
        when(userRepository.findByEmail("x@x.test")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.countUnread("x@x.test"));
    }

    @Test
    @DisplayName("Notification : markRead est idempotent (la date de première lecture est conservée)")
    void markRead_idempotent() {
        Notification n = notif(10L, fatima);
        n.markRead();
        LocalDateTime first = n.getReadAt();
        n.markRead();
        assertEquals(first, n.getReadAt());
    }

    // ---------- déclencheurs ----------

    private Defense defenseFor(Internship internship) {
        Salle salle = mock(Salle.class);
        lenient().when(salle.getName()).thenReturn("Amphi A");
        Defense defense = new Defense();
        defense.setInternship(internship);
        defense.plan(LocalDate.of(2026, 12, 20), LocalTime.of(9, 0), LocalTime.of(10, 0),
                DefenseMode.ONSITE, salle, null);
        return defense;
    }

    private Internship internshipOf(User studentUser) {
        Student student = mock(Student.class);
        when(student.getUser()).thenReturn(studentUser);
        Internship internship = new Internship();
        internship.setStudent(student);
        internship.setSubject("Plateforme IA");
        return internship;
    }

    private DefenseJuryMember juryMember(User teacherUser, JuryRole role) {
        Teacher teacher = mock(Teacher.class);
        when(teacher.getUser()).thenReturn(teacherUser);
        return new DefenseJuryMember(new Defense(), teacher, role);
    }

    @Test
    @DisplayName("defensePlanned : l'étudiant et chaque membre du jury reçoivent leur notification")
    void defensePlanned_notifiesStudentAndJury() {
        User prof1 = user(7L, "p1@pgdi.test", "Nadia", "Benali");
        User prof2 = user(8L, "p2@pgdi.test", "Omar", "Idrissi");
        Defense defense = defenseFor(internshipOf(fatima));

        service.defensePlanned(defense, List.of(juryMember(prof1, JuryRole.SUPERVISOR),
                juryMember(prof2, JuryRole.PRESIDENT)));

        List<Notification> saved = savedNotifications();
        assertEquals(3, saved.size());
        assertTrue(saved.stream().allMatch(n -> n.getType() == NotificationType.DEFENSE_PLANNED));
        Notification forStudent = saved.stream().filter(n -> n.getRecipient() == fatima).findFirst().orElseThrow();
        assertTrue(forStudent.getMessage().contains("20/12/2026"));
        assertTrue(forStudent.getMessage().contains("Amphi A"));
        assertEquals("/stages", forStudent.getLink());
        Notification forJury = saved.stream().filter(n -> n.getRecipient() == prof2).findFirst().orElseThrow();
        assertTrue(forJury.getMessage().contains("Fatima Zahra"));
        assertEquals("/stages/encadrements", forJury.getLink());
    }

    @Test
    @DisplayName("defenseCancelled : l'étudiant et le jury sont prévenus de l'annulation")
    void defenseCancelled_notifiesStudentAndJury() {
        User prof = user(7L, "p1@pgdi.test", "Nadia", "Benali");
        Defense defense = defenseFor(internshipOf(fatima));

        service.defenseCancelled(defense, List.of(juryMember(prof, JuryRole.SUPERVISOR)));

        List<Notification> saved = savedNotifications();
        assertEquals(2, saved.size());
        assertTrue(saved.stream().allMatch(n -> n.getType() == NotificationType.DEFENSE_CANCELLED));
    }

    @Test
    @DisplayName("agreementDecided : convention validée")
    void agreementDecided_validated() {
        Internship internship = internshipOf(fatima);
        internship.setStatus(InternshipStatus.VALIDATED);

        service.agreementDecided(internship);

        Notification n = savedNotifications().get(0);
        assertEquals(NotificationType.AGREEMENT_VALIDATED, n.getType());
        assertSame(fatima, n.getRecipient());
    }

    @Test
    @DisplayName("agreementDecided : convention refusée, le motif est repris dans le message")
    void agreementDecided_rejected() {
        Internship internship = internshipOf(fatima);
        internship.setStatus(InternshipStatus.REJECTED);
        ReflectionTestUtils.setField(internship, "validationComment", "Dates incohérentes");

        service.agreementDecided(internship);

        Notification n = savedNotifications().get(0);
        assertEquals(NotificationType.AGREEMENT_REJECTED, n.getType());
        assertTrue(n.getMessage().contains("Dates incohérentes"));
    }

    @Test
    @DisplayName("gradePublished : seul l'étudiant concerné est notifié, sans révéler la note")
    void gradePublished_onlyStudent() {
        ModuleCours module = new ModuleCours();
        module.setNom("Algorithmique");
        Student student = mock(Student.class);
        when(student.getUser()).thenReturn(fatima);
        Grade grade = new Grade();
        grade.setStudent(student);
        grade.setModule(module);
        grade.setScore(new java.math.BigDecimal("15.50"));

        service.gradePublished(grade);

        List<Notification> saved = savedNotifications();
        assertEquals(1, saved.size());
        assertSame(fatima, saved.get(0).getRecipient());
        assertTrue(saved.get(0).getMessage().contains("Algorithmique"));
        assertFalse(saved.get(0).getMessage().contains("15"));
    }

    @Test
    @DisplayName("gradePublished : étudiant sans compte utilisateur -> aucune notification, pas d'erreur")
    void gradePublished_studentWithoutAccount() {
        Student student = mock(Student.class);
        when(student.getUser()).thenReturn(null);
        Grade grade = new Grade();
        grade.setStudent(student);

        assertDoesNotThrow(() -> service.gradePublished(grade));
        verify(notificationRepository, never()).save(any());
    }

    @Test
    @DisplayName("absenceJustified : l'étudiant est prévenu")
    void absenceJustified_notifiesStudent() {
        ModuleCours module = new ModuleCours();
        module.setNom("Réseaux");
        Student student = mock(Student.class);
        when(student.getUser()).thenReturn(fatima);
        Absence absence = new Absence();
        absence.setStudent(student);
        absence.setModule(module);
        absence.setDate(LocalDate.of(2026, 11, 25));

        service.absenceJustified(absence);

        Notification n = savedNotifications().get(0);
        assertEquals(NotificationType.ABSENCE_JUSTIFIED, n.getType());
        assertSame(fatima, n.getRecipient());
        assertTrue(n.getMessage().contains("25/11/2026"));
        assertEquals("/absences", n.getLink());
    }

    @Test
    @DisplayName("urgentAnnouncement : tous les comptes actifs sauf l'auteur et les comptes supprimés")
    void urgentAnnouncement_excludesAuthorAndDeleted() {
        User author = user(9L, "chef@pgdi.test", "Karim", "Alaoui");
        User deleted = user(3L, "old@pgdi.test", "Ancien", "Compte");
        deleted.setDeletedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
        when(userRepository.findByEnabled(true)).thenReturn(List.of(author, fatima, yassine, deleted));

        Announcement announcement = new Announcement();
        announcement.setTitle("Examens reportés");
        announcement.setAuthor(author);

        service.urgentAnnouncement(announcement);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<Notification>> captor = ArgumentCaptor.forClass(Iterable.class);
        verify(notificationRepository).saveAll(captor.capture());
        List<Notification> sent = new java.util.ArrayList<>();
        captor.getValue().forEach(sent::add);
        assertEquals(2, sent.size());
        assertTrue(sent.stream().noneMatch(n -> n.getRecipient() == author || n.getRecipient() == deleted));
        assertTrue(sent.stream().allMatch(n -> n.getType() == NotificationType.URGENT_ANNOUNCEMENT));
        assertEquals("/actualites", sent.get(0).getLink());
    }
}
