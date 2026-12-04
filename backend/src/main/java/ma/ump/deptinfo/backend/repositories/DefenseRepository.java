package ma.ump.deptinfo.backend.repositories;

import ma.ump.deptinfo.backend.entities.Defense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

public interface DefenseRepository extends JpaRepository<Defense, Long> {

    Optional<Defense> findByInternshipId(Long internshipId);

    // Une salle ne peut pas accueillir deux soutenances planifiées qui se chevauchent
    @Query("select count(d) > 0 from Defense d "
            + "where d.salle.id = :salleId and d.defenseDate = :date "
            + "and d.status = ma.ump.deptinfo.backend.entities.DefenseStatus.PLANNED "
            + "and d.startTime < :end and d.endTime > :start "
            + "and d.internship.id <> :internshipId")
    boolean existsRoomConflict(@Param("salleId") Long salleId,
                               @Param("date") LocalDate date,
                               @Param("start") LocalTime start,
                               @Param("end") LocalTime end,
                               @Param("internshipId") Long internshipId);
}
