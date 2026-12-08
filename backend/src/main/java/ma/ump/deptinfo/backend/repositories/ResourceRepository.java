package ma.ump.deptinfo.backend.repositories;

import ma.ump.deptinfo.backend.entities.Resource;
import ma.ump.deptinfo.backend.entities.ResourceType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ResourceRepository extends JpaRepository<Resource, Long> {
    boolean existsByModuleId(Long moduleId);
    @Query("select r from Resource r join fetch r.module m left join fetch r.author a join fetch r.uploadedBy "
            + "where (:moduleId is null or m.id = :moduleId) "
            + "and (:type is null or r.resourceType = :type) "
            + "and (:teacherUserId is null or m.enseignant.id = :teacherUserId) "
            + "order by r.createdAt desc")
    List<Resource> findForTeacherOrManager(@Param("moduleId") Long moduleId,
            @Param("type") ResourceType type, @Param("teacherUserId") Long teacherUserId);

    @Query("select r from Resource r join fetch r.module m left join fetch r.author a join fetch r.uploadedBy "
            + "where r.published = true "
            + "and (:moduleId is null or m.id = :moduleId) "
            + "and (:type is null or r.resourceType = :type) "
            + "and exists (select e.id from Enrollment e where e.student.id = :studentId "
            + "and e.filiere.id = m.filiere.id and e.academicYear.current = true "
            + "and e.status in :statuses) order by r.createdAt desc")
    List<Resource> findAccessibleToStudent(@Param("studentId") Long studentId,
            @Param("moduleId") Long moduleId, @Param("type") ResourceType type,
            @Param("statuses") List<ma.ump.deptinfo.backend.entities.EnrollmentStatus> statuses);

    @Query("select r from Resource r join fetch r.module m left join fetch r.author a join fetch r.uploadedBy where r.id = :id")
    Optional<Resource> findDetailedById(@Param("id") Long id);
}
