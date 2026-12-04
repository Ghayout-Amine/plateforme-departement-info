package ma.ump.deptinfo.backend.entities;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Soutenance d'un PFE (PGDI2026-100, US58/US59). Table defenses : une seule soutenance par stage.
 * Le jury est dans la table defense_jury_members (voir DefenseJuryMember).
 */
@Entity
@Table(name = "defenses")
public class Defense extends BaseEntity {

    @Column(name = "defense_date", nullable = false)
    private LocalDate defenseDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time")
    private LocalTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DefenseMode mode = DefenseMode.ONSITE;

    @Column(name = "meeting_link", length = 255)
    private String meetingLink;

    @Column(name = "final_score", precision = 5, scale = 2)
    private BigDecimal finalScore;

    @Column(length = 30)
    private String mention;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DefenseStatus status = DefenseStatus.PLANNED;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "internship_id", nullable = false, unique = true)
    private Internship internship;

    // Null quand la soutenance est en ligne
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "salle_id")
    private Salle salle;

    public Defense() {
    }

    /** (Re)planifie la soutenance : efface un éventuel résultat précédent. */
    public void plan(LocalDate date, LocalTime start, LocalTime end, DefenseMode mode,
                     Salle salle, String meetingLink) {
        this.defenseDate = date;
        this.startTime = start;
        this.endTime = end;
        this.mode = mode;
        this.salle = mode == DefenseMode.ONSITE ? salle : null;
        this.meetingLink = mode == DefenseMode.ONLINE ? meetingLink : null;
        this.status = DefenseStatus.PLANNED;
        this.finalScore = null;
        this.mention = null;
    }

    /** Enregistre la note finale /20 : la soutenance est terminée et la mention est calculée. */
    public void recordResult(BigDecimal score) {
        this.finalScore = score;
        this.mention = mentionFor(score);
        this.status = DefenseStatus.DONE;
    }

    public void cancel() {
        this.status = DefenseStatus.CANCELLED;
    }

    /** Mention selon la note /20. */
    public static String mentionFor(BigDecimal score) {
        if (score.compareTo(new BigDecimal("16")) >= 0) return "Très bien";
        if (score.compareTo(new BigDecimal("14")) >= 0) return "Bien";
        if (score.compareTo(new BigDecimal("12")) >= 0) return "Assez bien";
        if (score.compareTo(new BigDecimal("10")) >= 0) return "Passable";
        return "Insuffisant";
    }

    public LocalDate getDefenseDate() { return defenseDate; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public DefenseMode getMode() { return mode; }
    public String getMeetingLink() { return meetingLink; }
    public BigDecimal getFinalScore() { return finalScore; }
    public String getMention() { return mention; }
    public DefenseStatus getStatus() { return status; }
    public Internship getInternship() { return internship; }
    public void setInternship(Internship internship) { this.internship = internship; }
    public Salle getSalle() { return salle; }
}
