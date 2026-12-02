package ma.ump.deptinfo.backend.repositories;

import ma.ump.deptinfo.backend.entities.ApplicationStatus;
import ma.ump.deptinfo.backend.entities.ApplicationTracking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** PGDI2026-102 : favoris et suivi des candidatures des étudiants. */
public interface ApplicationTrackingRepository extends JpaRepository<ApplicationTracking, Long> {

    List<ApplicationTracking> findByStudentIdOrderByUpdatedAtDesc(Long studentId);

    List<ApplicationTracking> findByStudentIdAndStatusOrderByUpdatedAtDesc(Long studentId, ApplicationStatus status);

    Optional<ApplicationTracking> findByStudentIdAndOfferUrl(Long studentId, String offerUrl);

    Optional<ApplicationTracking> findByIdAndStudentId(Long id, Long studentId);

    long countByStudentId(Long studentId);

    /** Nombre de suivis par étape pour un étudiant : [status, count]. */
    @Query("SELECT t.status, COUNT(t) FROM ApplicationTracking t WHERE t.student.id = :studentId GROUP BY t.status")
    List<Object[]> countByStatusForStudent(@Param("studentId") Long studentId);

    /** Nombre de suivis par étape pour tout le département : [status, count]. */
    @Query("SELECT t.status, COUNT(t) FROM ApplicationTracking t GROUP BY t.status")
    List<Object[]> countByStatus();

    /** Nombre d'étudiants qui suivent au moins une offre. */
    @Query("SELECT COUNT(DISTINCT t.student.id) FROM ApplicationTracking t")
    long countDistinctStudents();

    /** Prochaines échéances (entretien, relance) d'un étudiant, à partir d'une date. */
    @Query("""
            SELECT t FROM ApplicationTracking t
            WHERE t.student.id = :studentId AND t.nextStepAt >= :from
            ORDER BY t.nextStepAt ASC
            """)
    List<ApplicationTracking> findUpcomingSteps(@Param("studentId") Long studentId, @Param("from") LocalDate from);
}
