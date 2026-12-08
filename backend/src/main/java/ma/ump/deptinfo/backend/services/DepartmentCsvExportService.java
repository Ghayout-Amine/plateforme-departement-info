package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** Department CSV exports. Text is neutralized for spreadsheet formula execution. */
@Service
public class DepartmentCsvExportService {
    private static final char SEP = ';';
    private final StudentRepository studentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final GradeRepository gradeRepository;
    private final AbsenceRepository absenceRepository;
    private final AcademicYearRepository academicYearRepository;
    private final FiliereRepository filiereRepository;
    private final ModuleCoursRepository moduleRepository;

    public DepartmentCsvExportService(StudentRepository studentRepository, EnrollmentRepository enrollmentRepository,
                                      GradeRepository gradeRepository, AbsenceRepository absenceRepository,
                                      AcademicYearRepository academicYearRepository, FiliereRepository filiereRepository,
                                      ModuleCoursRepository moduleRepository) {
        this.studentRepository = studentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.gradeRepository = gradeRepository;
        this.absenceRepository = absenceRepository;
        this.academicYearRepository = academicYearRepository;
        this.filiereRepository = filiereRepository;
        this.moduleRepository = moduleRepository;
    }

    @Transactional(readOnly = true)
    public byte[] students(Long academicYearId, Long filiereId) {
        if (academicYearId != null && !academicYearRepository.existsById(academicYearId))
            throw new ResourceNotFoundException("Année universitaire introuvable : " + academicYearId);
        if (filiereId != null && !filiereRepository.existsById(filiereId))
            throw new ResourceNotFoundException("Filière introuvable : " + filiereId);
        List<Enrollment> enrollments = enrollmentRepository.search(academicYearId, filiereId, null).stream()
                .sorted(Comparator.comparing((Enrollment e) -> e.getAcademicYear().getStartDate()).reversed())
                .toList();
        Map<Long, Enrollment> enrollmentByStudent = enrollments.stream()
                .collect(Collectors.toMap(e -> e.getStudent().getId(), e -> e, (first, ignored) -> first, LinkedHashMap::new));
        List<Student> students = (academicYearId == null && filiereId == null
                ? studentRepository.findAll()
                : enrollmentByStudent.values().stream().map(Enrollment::getStudent).toList()).stream()
                .sorted(Comparator.comparing((Student s) -> s.getUser().getLastName(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(s -> s.getUser().getFirstName(), String.CASE_INSENSITIVE_ORDER)).toList();
        StringBuilder csv = new StringBuilder("N° étudiant;Nom;Prénom;Email institutionnel;Filière;Groupe;Année universitaire;Statut inscription\r\n");
        for (Student s : students) {
            Enrollment e = enrollmentByStudent.get(s.getId());
            row(csv, text(s.getStudentNumber()), text(s.getUser().getLastName()), text(s.getUser().getFirstName()),
                    text(s.getUser().getEmail()), text(e == null ? "" : e.getFiliere().getNom()),
                    text(e == null || e.getGroupe() == null ? "" : e.getGroupe().getName()),
                    text(e == null ? "" : e.getAcademicYear().getLabel()), text(e == null ? "" : e.getStatus().name()));
        }
        return bom(csv);
    }

    @Transactional(readOnly = true)
    public byte[] grades(Long moduleId) {
        if (moduleId == null) throw new BadRequestException("Le module est obligatoire pour l'export des notes.");
        if (!moduleRepository.existsById(moduleId)) throw new ResourceNotFoundException("Module introuvable : " + moduleId);
        List<Grade> grades = gradeRepository.findByModuleId(moduleId).stream()
                .filter(g -> g.getStatus() == GradeStatus.PUBLISHED)
                .sorted(Comparator.comparing(g -> g.getStudent().getStudentNumber())).toList();
        StringBuilder csv = new StringBuilder("Code module;Module;N° étudiant;Nom;Prénom;Type;Note / 20;Coefficient;Date de session;Statut\r\n");
        for (Grade g : grades) {
            row(csv, text(g.getModule().getCode()), text(g.getModule().getNom()), text(g.getStudent().getStudentNumber()),
                    text(g.getStudent().getUser().getLastName()), text(g.getStudent().getUser().getFirstName()),
                    text(g.getType().name()), numeric(g.getScore().toPlainString()), numeric(g.getCoefficient().toPlainString()),
                    text(g.getSessionDate().toString()), text(g.getStatus().name()));
        }
        return bom(csv);
    }

    @Transactional(readOnly = true)
    public byte[] absences(Long moduleId, LocalDate from, LocalDate to) {
        if (moduleId != null && !moduleRepository.existsById(moduleId))
            throw new ResourceNotFoundException("Module introuvable : " + moduleId);
        if (from != null && to != null && to.isBefore(from))
            throw new BadRequestException("La date de fin doit être postérieure à la date de début.");
        List<Absence> absences = absenceRepository.findForExport(moduleId, from, to);
        StringBuilder csv = new StringBuilder("N° étudiant;Nom;Prénom;Code module;Module;Date;Séance;Statut de justification\r\n");
        for (Absence a : absences) {
            row(csv, text(a.getStudent().getStudentNumber()), text(a.getStudent().getUser().getLastName()),
                    text(a.getStudent().getUser().getFirstName()), text(a.getModule().getCode()), text(a.getModule().getNom()),
                    text(a.getDate().toString()), text(a.getSessionTime()), text(a.getStatus().name()));
        }
        return bom(csv);
    }

    private static Cell text(String value) { return new Cell(value == null ? "" : value, false); }
    private static Cell numeric(String value) { return new Cell(value, true); }
    private static byte[] bom(StringBuilder csv) {
        byte[] body = csv.toString().getBytes(StandardCharsets.UTF_8);
        byte[] result = new byte[body.length + 3];
        result[0] = (byte) 0xEF; result[1] = (byte) 0xBB; result[2] = (byte) 0xBF;
        System.arraycopy(body, 0, result, 3, body.length);
        return result;
    }
    private static void row(StringBuilder out, Cell... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) out.append(SEP);
            String value = cells[i].value;
            if (!cells[i].numeric) value = neutralize(value);
            out.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        out.append("\r\n");
    }
    private static String neutralize(String value) {
        String cleaned = value.replaceAll("[\\p{Cc}&&[^\\r\\n\\t]]", "");
        int i = 0;
        while (i < cleaned.length() && Character.isWhitespace(cleaned.charAt(i))) i++;
        if (i < cleaned.length() && "=+-@".indexOf(cleaned.charAt(i)) >= 0) return "'" + cleaned;
        return cleaned;
    }
    private record Cell(String value, boolean numeric) { }
}
