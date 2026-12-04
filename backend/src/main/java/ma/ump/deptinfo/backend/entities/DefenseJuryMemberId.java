package ma.ump.deptinfo.backend.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

/** Clé composite (soutenance, enseignant) de la table defense_jury_members. */
@Embeddable
public class DefenseJuryMemberId implements Serializable {

    @Column(name = "defense_id")
    private Long defenseId;

    @Column(name = "teacher_id")
    private Long teacherId;

    public DefenseJuryMemberId() {
    }

    public DefenseJuryMemberId(Long defenseId, Long teacherId) {
        this.defenseId = defenseId;
        this.teacherId = teacherId;
    }

    public Long getDefenseId() { return defenseId; }
    public Long getTeacherId() { return teacherId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DefenseJuryMemberId other)) return false;
        return Objects.equals(defenseId, other.defenseId) && Objects.equals(teacherId, other.teacherId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(defenseId, teacherId);
    }
}
