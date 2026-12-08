package ma.ump.deptinfo.backend.services.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * PGDI2026-105 : classement déterministe des enseignants pour un PFE (sans IA).
 * <ul>
 *   <li>adéquation sujet / spécialité : mots communs + grands domaines (web, data/IA, sécurité, réseaux…) ;</li>
 *   <li>équilibre de charge : moins d'encadrements en cours = mieux classé ;</li>
 *   <li>grade : le président du jury est choisi parmi les plus gradés (PES &gt; PH &gt; PA).</li>
 * </ul>
 * Sert à la fois de présélection envoyée au modèle et de solution de repli si l'IA est indisponible
 * ou propose un enseignant hors liste / indisponible.
 */
public final class PfeStaffingPlanner {

    /** Enseignant candidat : busyReason non nul = indisponible sur le créneau demandé. */
    public record Candidate(Long id, String name, String academicTitle, String specialty, String bio,
                            int supervisions, String busyReason) {
        public boolean available() {
            return busyReason == null;
        }
    }

    public record Ranked(Candidate candidate, int matchScore) {
    }

    public record Plan(Ranked supervisor, List<Ranked> jury) {
    }

    static final Map<String, Set<String>> DOMAINS = Map.of(
            "web & logiciel", Set.of("web", "java", "spring", "angular", "react", "javascript", "typescript", "frontend",
                    "backend", "fullstack", "logiciel", "genie", "developpement", "microservices", "api", "php", "laravel"),
            "données & IA", Set.of("donnees", "data", "ia", "ai", "intelligence", "artificielle", "machine", "learning",
                    "deep", "neurones", "nlp", "vision", "python", "bigdata", "analyse", "prediction", "bi", "decisionnel"),
            "sécurité", Set.of("securite", "cybersecurite", "cyber", "cryptographie", "intrusion", "intrusions", "audit",
                    "pentest", "vulnerabilites", "attaques", "malware", "forensic"),
            "réseaux & cloud", Set.of("reseau", "reseaux", "cloud", "devops", "docker", "kubernetes", "infrastructure",
                    "systemes", "linux", "virtualisation", "telecom", "iot", "embarque"),
            "mobile", Set.of("mobile", "android", "flutter", "kotlin", "swift"),
            "bases de données", Set.of("sql", "bases", "base", "oracle", "mysql", "postgresql", "nosql", "mongodb"),
            "systèmes d'information", Set.of("erp", "information", "gestion", "processus", "uml", "merise", "sap", "odoo"));

    private PfeStaffingPlanner() {
    }

    /** Domaines reconnus dans un texte (sujet de PFE ou spécialité). */
    public static Set<String> domains(String text) {
        Set<String> words = AiText.keywords(text);
        Set<String> found = new LinkedHashSet<>();
        DOMAINS.forEach((domain, markers) -> {
            if (markers.stream().anyMatch(words::contains)) found.add(domain);
        });
        return found;
    }

    /** Score d'adéquation 0..100 entre le sujet et le profil (spécialité, bio) d'un enseignant. */
    public static int matchScore(String subject, Candidate c) {
        String profile = (c.specialty() == null ? "" : c.specialty()) + " " + (c.bio() == null ? "" : c.bio());
        Set<String> subjectDomains = domains(subject);
        Set<String> profileDomains = domains(profile);
        long commonDomains = subjectDomains.stream().filter(profileDomains::contains).count();
        Set<String> subjectWords = AiText.keywords(subject);
        long commonWords = AiText.keywords(profile).stream().filter(subjectWords::contains).count();
        int score = (int) (commonDomains * 35 + commonWords * 10);
        return Math.min(100, score);
    }

    /** Rang du grade : PES (3) &gt; PH / MC (2) &gt; PA (1) &gt; autre (0). */
    public static int titleRank(String academicTitle) {
        String t = AiText.normalize(academicTitle);
        if (t.isEmpty()) return 0;
        Set<String> tokens = new java.util.HashSet<>(java.util.Arrays.asList(t.split("[^a-z]+")));
        if (tokens.contains("pes") || t.contains("enseignement superieur")) return 3;
        if (tokens.contains("ph") || tokens.contains("mc") || t.contains("habilite") || t.contains("conferences")) return 2;
        if (tokens.contains("pa") || t.contains("assistant")) return 1;
        return tokens.contains("professeur") ? 2 : 0;
    }

    /** Candidats classés : adéquation décroissante, puis charge croissante, puis grade décroissant. */
    public static List<Ranked> rank(String subject, List<Candidate> candidates) {
        return candidates.stream()
                .map(c -> new Ranked(c, matchScore(subject, c)))
                .sorted(Comparator.comparingInt((Ranked r) -> -r.matchScore())
                        .thenComparingInt(r -> r.candidate().supervisions())
                        .thenComparingInt(r -> -titleRank(r.candidate().academicTitle()))
                        .thenComparing(r -> r.candidate().name() == null ? "" : r.candidate().name()))
                .toList();
    }

    /**
     * Solution de repli : encadrant (s'il n'est pas déjà affecté) puis jury de 2 ou 3 membres disponibles,
     * le plus gradé des retenus devenant président.
     */
    public static Plan fallback(String subject, List<Candidate> candidates, Long fixedSupervisorId) {
        List<Ranked> ranked = rank(subject, candidates);
        Ranked supervisor = null;
        if (fixedSupervisorId != null) {
            supervisor = ranked.stream().filter(r -> fixedSupervisorId.equals(r.candidate().id())).findFirst().orElse(null);
        } else {
            supervisor = ranked.stream().filter(r -> r.candidate().available()).findFirst().orElse(null);
        }
        Long supervisorId = supervisor == null ? fixedSupervisorId : supervisor.candidate().id();
        List<Ranked> pool = ranked.stream()
                .filter(r -> r.candidate().available() && !r.candidate().id().equals(supervisorId))
                .limit(3)
                .toList();
        List<Ranked> jury = new ArrayList<>(pool);
        jury.sort(Comparator.comparingInt((Ranked r) -> -titleRank(r.candidate().academicTitle()))
                .thenComparingInt(r -> -r.matchScore()));
        return new Plan(supervisor, jury);
    }
}
