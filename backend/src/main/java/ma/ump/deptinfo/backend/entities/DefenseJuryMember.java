package ma.ump.deptinfo.backend.entities;

import jakarta.persistence.*;

/** Membre du jury d'une soutenance (table defense_jury_members). */
@Entity
@Table(name = "defense_jury_members")
public class DefenseJuryMember {

    @EmbeddedId
    private DefenseJuryMemberId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("defenseId")
    @JoinColumn(name = "defense_id")
    private Defense defense;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("teacherId")
    @JoinColumn(name = "teacher_id")
    private Teacher teacher;

    @Enumerated(EnumType.STRING)
    @Column(name = "jury_role", nullable = false, length = 20)
    private JuryRole juryRole;

    public DefenseJuryMember() {
    }

    public DefenseJuryMember(Defense defense, Teacher teacher, JuryRole role) {
        this.id = new DefenseJuryMemberId(defense.getId(), teacher.getId());
        this.defense = defense;
        this.teacher = teacher;
        this.juryRole = role;
    }

    public DefenseJuryMemberId getId() { return id; }
    public Defense getDefense() { return defense; }
    public Teacher getTeacher() { return teacher; }
    public JuryRole getJuryRole() { return juryRole; }
}
