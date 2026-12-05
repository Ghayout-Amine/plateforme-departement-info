package ma.ump.deptinfo.backend.repositories;

import ma.ump.deptinfo.backend.entities.DefenseJuryMember;
import ma.ump.deptinfo.backend.entities.DefenseJuryMemberId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public interface DefenseJuryMemberRepository extends JpaRepository<DefenseJuryMember, DefenseJuryMemberId> {

    List<DefenseJuryMember> findByDefenseId(Long defenseId);

    List<DefenseJuryMember> findByTeacherId(Long teacherId);

    void deleteByDefenseId(Long defenseId);

    // Un enseignant (encadrant ou membre du jury) ne peut pas assister à deux soutenances qui se chevauchent
    @Query("select count(m) > 0 from DefenseJuryMember m join m.defense d "
            + "where m.teacher.id = :teacherId and d.defenseDate = :date "
            + "and d.status = ma.ump.deptinfo.backend.entities.DefenseStatus.PLANNED "
            + "and d.startTime < :end and d.endTime > :start "
            + "and d.internship.id <> :internshipId")
    boolean existsTeacherConflict(@Param("teacherId") Long teacherId,
                                  @Param("date") LocalDate date,
                                  @Param("start") LocalTime start,
                                  @Param("end") LocalTime end,
                                  @Param("internshipId") Long internshipId);
}
