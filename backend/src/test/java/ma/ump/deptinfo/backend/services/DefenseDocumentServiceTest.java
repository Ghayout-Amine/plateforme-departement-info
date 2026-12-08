package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.DefenseJuryMemberRepository;
import ma.ump.deptinfo.backend.repositories.DefenseRepository;
import ma.ump.deptinfo.backend.repositories.EnrollmentRepository;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DefenseDocumentServiceTest {
    @Test
    void createsReadablePdfOnlyForCompletedPfeWithFinalScore() throws Exception {
        DefenseRepository defenses = mock(DefenseRepository.class);
        DefenseJuryMemberRepository jury = mock(DefenseJuryMemberRepository.class);
        EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
        Internship internship = new Internship(); internship.setInternshipType(InternshipType.PFE); internship.setSubject("Étude des données");
        Student student = new Student(); assignId(student, 7L); student.setStudentNumber("PGDI-007");
        User user = new User(); user.setFirstName("Élodie"); user.setLastName("O'Neil"); student.setUser(user); internship.setStudent(student);
        Defense defense = new Defense(); assignId(defense, 9L); defense.setInternship(internship);
        defense.plan(LocalDate.of(2026, 12, 1), LocalTime.NOON, LocalTime.of(14, 0), DefenseMode.ONSITE, null, null);
        defense.recordResult(new BigDecimal("16.50"));
        when(defenses.findByInternshipId(9L)).thenReturn(Optional.of(defense));
        when(jury.findByDefenseId(9L)).thenReturn(List.of());
        when(enrollments.findByStudentIdOrderByAcademicYearStartDateDesc(7L)).thenReturn(List.of());
        DefenseDocumentService service = new DefenseDocumentService(defenses, jury, enrollments);

        byte[] pdf = service.pv(9L);
        assertTrue(new String(pdf, 0, 8, java.nio.charset.StandardCharsets.US_ASCII).startsWith("%PDF-"));
        try (var doc = Loader.loadPDF(pdf)) {
            assertEquals(595.28f, doc.getPage(0).getMediaBox().getWidth(), 1.0f);
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("PROCÈS-VERBAL") || text.contains("PROCES-VERBAL"));
            assertTrue(text.contains("Élodie"));
            assertTrue(text.contains("16.5 / 20"));
        }
        byte[] attestation = service.attestation(9L);
        try (var doc = Loader.loadPDF(attestation)) {
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("ATTESTATION DE SOUTENANCE PFE"));
            assertTrue(text.contains("non signe"));
        }
        org.springframework.test.util.ReflectionTestUtils.setField(defense, "finalScore", null);
        assertThrows(BadRequestException.class, () -> service.attestation(9L));
        when(defenses.findByInternshipId(100L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.pv(100L));
        defense.recordResult(new BigDecimal("16.50"));
        defense.plan(LocalDate.of(2026, 12, 1), LocalTime.NOON, LocalTime.of(14, 0), DefenseMode.ONSITE, null, null);
        assertThrows(BadRequestException.class, () -> service.pv(9L));
    }

    private static void assignId(BaseEntity entity, Long id) throws ReflectiveOperationException {
        Field field = BaseEntity.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }
}
