package ma.ump.deptinfo.backend.controllers;

import ma.ump.deptinfo.backend.services.DepartmentCsvExportService;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/exports")
@PreAuthorize("hasAnyRole('ADMIN', 'CHEF_DEPARTEMENT')")
public class DepartmentExportController {
    private static final MediaType CSV_UTF8 = new MediaType("text", "csv", StandardCharsets.UTF_8);
    private final DepartmentCsvExportService exports;

    public DepartmentExportController(DepartmentCsvExportService exports) { this.exports = exports; }

    @GetMapping("/students")
    public ResponseEntity<byte[]> students(@RequestParam(required = false) Long academicYearId,
                                           @RequestParam(required = false) Long filiereId) {
        return csv("etudiants.csv", exports.students(academicYearId, filiereId));
    }

    @GetMapping("/grades")
    public ResponseEntity<byte[]> grades(@RequestParam Long moduleId) {
        return csv("notes-module-" + moduleId + ".csv", exports.grades(moduleId));
    }

    @GetMapping("/absences")
    public ResponseEntity<byte[]> absences(@RequestParam(required = false) Long moduleId,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (from != null && to != null && to.isBefore(from)) throw new BadRequestException("La date de fin doit être postérieure à la date de début.");
        return csv("absences.csv", exports.absences(moduleId, from, to));
    }

    private ResponseEntity<byte[]> csv(String filename, byte[] bytes) {
        return ResponseEntity.ok().contentType(CSV_UTF8).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
                .body(bytes);
    }
}
