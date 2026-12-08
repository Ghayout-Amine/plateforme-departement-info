package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.entities.Student;
import ma.ump.deptinfo.backend.entities.User;
import ma.ump.deptinfo.backend.entities.AcademicYear;
import ma.ump.deptinfo.backend.entities.Enrollment;
import ma.ump.deptinfo.backend.entities.Filiere;
import ma.ump.deptinfo.backend.entities.Grade;
import ma.ump.deptinfo.backend.entities.GradeStatus;
import ma.ump.deptinfo.backend.entities.GradeType;
import ma.ump.deptinfo.backend.entities.ModuleCours;
import ma.ump.deptinfo.backend.repositories.AbsenceRepository;
import ma.ump.deptinfo.backend.repositories.EnrollmentRepository;
import ma.ump.deptinfo.backend.repositories.GradeRepository;
import ma.ump.deptinfo.backend.repositories.AcademicYearRepository;
import ma.ump.deptinfo.backend.repositories.FiliereRepository;
import ma.ump.deptinfo.backend.repositories.ModuleCoursRepository;
import ma.ump.deptinfo.backend.repositories.StudentRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.springframework.test.util.ReflectionTestUtils;

class DepartmentCsvExportServiceTest {
    @Test
    void studentCsvUsesUtf8BomAndNeutralizesSpreadsheetFormula() {
        StudentRepository students = mock(StudentRepository.class);
        EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
        when(enrollments.search(null, null, null)).thenReturn(List.of());
        Student student = new Student();
        student.setStudentNumber("=HYPERLINK(\"https://bad\")");
        User user = new User(); user.setFirstName("  =2+2"); user.setLastName("O;\"Neil"); user.setEmail("elodie@example.test");
        student.setUser(user);
        when(students.findAll()).thenReturn(List.of(student));
        DepartmentCsvExportService service = new DepartmentCsvExportService(students, enrollments,
                mock(GradeRepository.class), mock(AbsenceRepository.class), mock(AcademicYearRepository.class),
                mock(FiliereRepository.class), mock(ModuleCoursRepository.class));

        byte[] csv = service.students(null, null);
        assertArrayEquals(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, new byte[]{csv[0], csv[1], csv[2]});
        String content = new String(csv, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(content.contains("'=HYPERLINK"));
        assertTrue(content.contains("'  =2+2"));
        assertTrue(content.contains("\"O;\"\"Neil\""));
        assertFalse(content.toLowerCase().contains("birth_date"));
    }

    @Test
    void gradeAndAbsenceExportsAreUtf8BomAndContainNoMedicalDetails() {
        GradeRepository grades = mock(GradeRepository.class);
        AbsenceRepository absences = mock(AbsenceRepository.class);
        ModuleCoursRepository modules = mock(ModuleCoursRepository.class);
        Grade published = new Grade();
        ModuleCours module = new ModuleCours(); module.setCode("BD101"); module.setNom("Bases de données");
        Student student = new Student(); student.setStudentNumber("PGDI-1");
        User user = new User(); user.setLastName("Alaoui"); user.setFirstName("Yasmine"); student.setUser(user);
        published.setModule(module); published.setStudent(student); published.setType(GradeType.EXAMEN_FINAL);
        published.setScore(new BigDecimal("17.50")); published.setCoefficient(new BigDecimal("2.00"));
        published.setSessionDate(LocalDate.of(2026, 12, 1)); published.setStatus(GradeStatus.PUBLISHED);
        Grade draft = new Grade(); draft.setModule(module); draft.setStudent(student); draft.setType(GradeType.EXAMEN_FINAL);
        draft.setScore(new BigDecimal("4.00")); draft.setCoefficient(BigDecimal.ONE);
        draft.setSessionDate(LocalDate.of(2026, 12, 2)); draft.setStatus(GradeStatus.DRAFT);
        when(modules.existsById(4L)).thenReturn(true);
        when(grades.findByModuleId(4L)).thenReturn(List.of(published, draft));
        when(absences.findForExport(null, null, null)).thenReturn(List.of());
        DepartmentCsvExportService service = new DepartmentCsvExportService(
                mock(StudentRepository.class), mock(EnrollmentRepository.class), grades, absences,
                mock(AcademicYearRepository.class), mock(FiliereRepository.class), modules);

        byte[] gradeCsv = service.grades(4L);
        assertBom(gradeCsv);
        String gradeContent = new String(gradeCsv, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(gradeContent.contains("PGDI-1"));
        assertTrue(gradeContent.contains("17.50"));
        assertFalse(gradeContent.contains("4.00"));
        byte[] csv = service.absences(null, null, null);
        assertBom(csv);
        String content = new String(csv, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(content.contains("Statut de justification"));
        assertFalse(content.toLowerCase().contains("motif"));
        assertFalse(content.toLowerCase().contains("justificatif_filename"));
    }

    @Test
    void studentExportRespectsYearAndFiliereFilters() {
        StudentRepository students = mock(StudentRepository.class);
        EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
        AcademicYearRepository years = mock(AcademicYearRepository.class);
        FiliereRepository filieres = mock(FiliereRepository.class);
        Student student = new Student(); ReflectionTestUtils.setField(student, "id", 2L);
        student.setStudentNumber("PGDI-002");
        User user = new User(); user.setFirstName("Nadia"); user.setLastName("Benali"); user.setEmail("nadia@pgdi.test");
        student.setUser(user);
        AcademicYear year = new AcademicYear(); ReflectionTestUtils.setField(year, "id", 11L);
        year.setStartDate(LocalDate.of(2026, 9, 1)); year.setLabel("2026-2027");
        Filiere filiere = new Filiere(); filiere.setId(3L); filiere.setNom("Master Informatique");
        Enrollment enrollment = new Enrollment(); enrollment.setStudent(student); enrollment.setFiliere(filiere);
        enrollment.setAcademicYear(year);
        when(years.existsById(11L)).thenReturn(true);
        when(filieres.existsById(3L)).thenReturn(true);
        when(enrollments.search(11L, 3L, null)).thenReturn(List.of(enrollment));
        DepartmentCsvExportService service = new DepartmentCsvExportService(students, enrollments,
                mock(GradeRepository.class), mock(AbsenceRepository.class), years, filieres, mock(ModuleCoursRepository.class));

        String content = new String(service.students(11L, 3L), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(content.contains("Nadia"));
        assertTrue(content.contains("Master Informatique"));
        verify(students, never()).findAll();
    }

    private static void assertBom(byte[] csv) {
        assertArrayEquals(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, new byte[]{csv[0], csv[1], csv[2]});
    }
}
