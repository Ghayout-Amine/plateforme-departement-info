package ma.ump.deptinfo.backend.services.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** PGDI2026-105 : classement déterministe encadrant / jury (présélection et repli de l'agent IA). */
class PfeStaffingPlannerTest {

    private static final String SUBJECT = "Plateforme web Spring Boot et Angular avec tableau de bord de données";

    private static PfeStaffingPlanner.Candidate teacher(long id, String name, String title, String specialty,
                                                         int supervisions, String busy) {
        return new PfeStaffingPlanner.Candidate(id, name, title, specialty, null, supervisions, busy);
    }

    @Test
    @DisplayName("domaines reconnus dans un sujet, accents et casse ignorés")
    void detectsDomains() {
        assertTrue(PfeStaffingPlanner.domains(SUBJECT).contains("web & logiciel"));
        assertTrue(PfeStaffingPlanner.domains("Détection d'intrusions par apprentissage MACHINE LEARNING").contains("sécurité"));
        assertTrue(PfeStaffingPlanner.domains("Détection d'intrusions par apprentissage MACHINE LEARNING").contains("données & IA"));
        assertTrue(PfeStaffingPlanner.domains("Organisation d'un festival").isEmpty());
    }

    @Test
    @DisplayName("adéquation : la spécialité proche du sujet obtient le meilleur score")
    void matchScoreFavoursRelatedSpecialty() {
        var web = teacher(1, "A", "PH", "Génie logiciel et développement web (Java, Angular)", 0, null);
        var network = teacher(2, "B", "PH", "Réseaux et télécommunications", 0, null);
        assertTrue(PfeStaffingPlanner.matchScore(SUBJECT, web) > PfeStaffingPlanner.matchScore(SUBJECT, network));
        assertEquals(0, PfeStaffingPlanner.matchScore(SUBJECT, teacher(3, "C", null, null, 0, null)));
        assertTrue(PfeStaffingPlanner.matchScore(SUBJECT, web) <= 100);
    }

    @Test
    @DisplayName("grade : PES > PH > PA, sans faux positif")
    void titleRanks() {
        assertEquals(3, PfeStaffingPlanner.titleRank("Professeur de l'Enseignement Supérieur"));
        assertEquals(3, PfeStaffingPlanner.titleRank("PES"));
        assertEquals(2, PfeStaffingPlanner.titleRank("Professeur Habilité"));
        assertEquals(1, PfeStaffingPlanner.titleRank("Professeur Assistant"));
        assertEquals(0, PfeStaffingPlanner.titleRank("Docteur en philosophie"));
        assertEquals(0, PfeStaffingPlanner.titleRank(null));
    }

    @Test
    @DisplayName("classement : à adéquation égale, le moins chargé passe devant")
    void rankBalancesLoad() {
        var busyWeb = teacher(1, "Alami", "PH", "Développement web", 4, null);
        var freeWeb = teacher(2, "Bennani", "PH", "Développement web", 1, null);
        List<PfeStaffingPlanner.Ranked> ranked = PfeStaffingPlanner.rank(SUBJECT, List.of(busyWeb, freeWeb));
        assertEquals(2L, ranked.get(0).candidate().id());
    }

    @Test
    @DisplayName("repli : encadrant disponible + jury sans l'encadrant, président le plus gradé, indisponibles exclus")
    void fallbackPlan() {
        var web = teacher(1, "Web", "PA", "Développement web Java Angular", 1, null);
        var data = teacher(2, "Data", "PES", "Données et intelligence artificielle", 2, null);
        var sec = teacher(3, "Secu", "PH", "Sécurité informatique", 0, null);
        var busy = teacher(4, "Occupe", "PES", "Développement web", 0, "cours à ce créneau");
        var other = teacher(5, "Autre", "PA", "Mathématiques", 0, null);

        PfeStaffingPlanner.Plan plan = PfeStaffingPlanner.fallback(SUBJECT, List.of(web, data, sec, busy, other), null);

        assertEquals(1L, plan.supervisor().candidate().id());
        assertEquals(3, plan.jury().size());
        assertTrue(plan.jury().stream().noneMatch(r -> r.candidate().id() == 1L || r.candidate().id() == 4L));
        assertEquals(2L, plan.jury().get(0).candidate().id(), "le PES devient président");
    }

    @Test
    @DisplayName("repli avec encadrant déjà affecté : il est conservé même s'il est moins pertinent")
    void fallbackKeepsAssignedSupervisor() {
        var web = teacher(1, "Web", "PH", "Développement web", 0, null);
        var math = teacher(2, "Math", "PA", "Mathématiques", 0, null);
        var data = teacher(3, "Data", "PES", "Données", 0, null);
        PfeStaffingPlanner.Plan plan = PfeStaffingPlanner.fallback(SUBJECT, List.of(web, math, data), 2L);
        assertEquals(2L, plan.supervisor().candidate().id());
        assertTrue(plan.jury().stream().noneMatch(r -> r.candidate().id() == 2L));
    }
}
