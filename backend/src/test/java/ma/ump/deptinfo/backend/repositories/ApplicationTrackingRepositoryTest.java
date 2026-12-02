package ma.ump.deptinfo.backend.repositories;

import jakarta.persistence.EntityManager;
import ma.ump.deptinfo.backend.entities.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** PGDI2026-102 : requêtes du suivi des candidatures (table application_trackings) sur H2. */
@SpringBootTest
@Transactional
class ApplicationTrackingRepositoryTest {

    @Autowired private EntityManager entityManager;
    @Autowired private ApplicationTrackingRepository repository;

    private Student omar;
    private Student nora;

    @BeforeEach
    void setUp() {
        omar = student("omar.at@t.local", "AT-001");
        nora = student("nora.at@t.local", "AT-002");
        tracking(omar, "https://x/1", ApplicationStatus.TO_REVIEW, null);
        tracking(omar, "https://x/2", ApplicationStatus.SENT, LocalDate.of(2026, 12, 10));
        tracking(omar, "https://x/3", ApplicationStatus.SENT, LocalDate.of(2026, 11, 20));
        tracking(nora, "https://x/1", ApplicationStatus.INTERVIEW, LocalDate.of(2026, 12, 5));
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    @DisplayName("comptage par étape : pour un étudiant et pour tout le département")
    void countsByStatus() {
        Map<ApplicationStatus, Long> mine = toMap(repository.countByStatusForStudent(omar.getId()));
        assertEquals(1L, mine.get(ApplicationStatus.TO_REVIEW));
        assertEquals(2L, mine.get(ApplicationStatus.SENT));
        assertNull(mine.get(ApplicationStatus.INTERVIEW));

        Map<ApplicationStatus, Long> all = toMap(repository.countByStatus());
        assertTrue(all.get(ApplicationStatus.SENT) >= 2);
        assertTrue(repository.countDistinctStudents() >= 2);
        assertEquals(3, repository.countByStudentId(omar.getId()));
    }

    @Test
    @DisplayName("prochaines échéances : à partir d'aujourd'hui, la plus proche d'abord")
    void upcomingSteps() {
        List<ApplicationTracking> steps = repository.findUpcomingSteps(omar.getId(), LocalDate.of(2026, 12, 1));
        assertEquals(1, steps.size());
        assertEquals("https://x/2", steps.get(0).getOfferUrl());
    }

    @Test
    @DisplayName("une offre est unique par étudiant, mais deux étudiants peuvent suivre la même")
    void uniquePerStudent() {
        // setUp : omar et nora suivent déjà tous les deux https://x/1 (autorisé entre étudiants différents)
        assertTrue(repository.findByStudentIdAndOfferUrl(omar.getId(), "https://x/1").isPresent());
        assertTrue(repository.findByStudentIdAndOfferUrl(nora.getId(), "https://x/1").isPresent());
        // avec un id IDENTITY, l'INSERT part dès persist() : le doublon doit donc être testé autour de persist + flush
        assertThrows(RuntimeException.class, () -> {
            tracking(omar, "https://x/1", ApplicationStatus.TO_REVIEW, null);
            entityManager.flush();
        }, "doublon pour le même étudiant");
    }

    @Test
    @DisplayName("un étudiant ne retrouve pas l'offre d'un autre par son id")
    void ownership() {
        Long noraTrackingId = repository.findByStudentIdAndOfferUrl(nora.getId(), "https://x/1").orElseThrow().getId();
        assertTrue(repository.findByIdAndStudentId(noraTrackingId, omar.getId()).isEmpty());
        assertTrue(repository.findByIdAndStudentId(noraTrackingId, nora.getId()).isPresent());
    }

    private static Map<ApplicationStatus, Long> toMap(List<Object[]> rows) {
        return rows.stream().collect(Collectors.toMap(r -> (ApplicationStatus) r[0], r -> ((Number) r[1]).longValue()));
    }

    private Student student(String email, String number) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash("test-hash");
        u.setFirstName("Test");
        u.setLastName(number);
        u.setRole(Role.ETUDIANT);
        u.setEnabled(true);
        entityManager.persist(u);
        Student s = new Student();
        s.setStudentNumber(number);
        s.setUser(u);
        entityManager.persist(s);
        return s;
    }

    private void tracking(Student s, String url, ApplicationStatus status, LocalDate nextStep) {
        ApplicationTracking t = new ApplicationTracking();
        t.setStudent(s);
        t.setPositionTitle("Stage " + url);
        t.setCompanyName("Acme");
        t.setOfferUrl(url);
        t.setStatus(status);
        t.setNextStepAt(nextStep);
        entityManager.persist(t);
    }
}
