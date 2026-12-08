package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.DefenseJuryMemberRepository;
import ma.ump.deptinfo.backend.repositories.DefenseRepository;
import ma.ump.deptinfo.backend.repositories.EnrollmentRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Generates a non-signed department PV / attendance certificate from a completed PFE defense. */
@Service
public class DefenseDocumentService {
    private static final PDType1Font REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private final DefenseRepository defenseRepository;
    private final DefenseJuryMemberRepository juryRepository;
    private final EnrollmentRepository enrollmentRepository;

    public DefenseDocumentService(DefenseRepository defenseRepository, DefenseJuryMemberRepository juryRepository,
                                  EnrollmentRepository enrollmentRepository) {
        this.defenseRepository = defenseRepository;
        this.juryRepository = juryRepository;
        this.enrollmentRepository = enrollmentRepository;
    }

    @Transactional(readOnly = true)
    public byte[] pv(Long internshipId) { return generate(internshipId, true); }

    @Transactional(readOnly = true)
    public byte[] attestation(Long internshipId) { return generate(internshipId, false); }

    private byte[] generate(Long internshipId, boolean pv) {
        Defense d = defenseRepository.findByInternshipId(internshipId)
                .orElseThrow(() -> new ResourceNotFoundException("Aucune soutenance trouvée pour ce PFE."));
        if (d.getInternship().getInternshipType() != InternshipType.PFE || d.getStatus() != DefenseStatus.DONE || d.getFinalScore() == null)
            throw new BadRequestException("Le document est disponible uniquement après une soutenance PFE terminée et notée.");
        Student student = d.getInternship().getStudent();
        List<Enrollment> history = enrollmentRepository.findByStudentIdOrderByAcademicYearStartDateDesc(student.getId());
        String filiere = history.isEmpty() ? "Non renseignée" : history.get(0).getFiliere().getNom();
        String year = history.isEmpty() ? "Non renseignée" : history.get(0).getAcademicYear().getLabel();
        String name = student.getUser().getFirstName() + " " + student.getUser().getLastName();
        String subject = d.getInternship().getSubject();
        List<String> jury = juryRepository.findByDefenseId(d.getId()).stream()
                .map(m -> m.getJuryRole().name() + " : " + m.getTeacher().getUser().getFirstName() + " " + m.getTeacher().getUser().getLastName())
                .toList();
        List<Line> lines = new ArrayList<>();
        lines.add(new Line("UNIVERSITÉ MOHAMMED PREMIER", true, 15));
        lines.add(new Line("Faculté des Sciences d'Oujda - Département Informatique", false, 10));
        lines.add(new Line("Année universitaire : " + year, false, 10));
        lines.add(new Line(pv ? "PROCES-VERBAL DE SOUTENANCE PFE" : "ATTESTATION DE SOUTENANCE PFE", true, 14));
        lines.add(new Line("", false, 10));
        lines.add(new Line("Étudiant : " + name + " (N° " + student.getStudentNumber() + ")", false, 11));
        lines.add(new Line("Formation : " + filiere, false, 11));
        lines.add(new Line("Sujet : " + safe(subject), false, 11));
        lines.add(new Line("Date de soutenance : " + d.getDefenseDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")), false, 11));
        if (pv) {
            lines.add(new Line("Note finale : " + d.getFinalScore().stripTrailingZeros().toPlainString() + " / 20", true, 11));
            if (d.getMention() != null && !d.getMention().isBlank()) lines.add(new Line("Mention : " + d.getMention(), false, 11));
            lines.add(new Line("", false, 10));
            lines.add(new Line("Jury (fonctions telles qu'enregistrees)", true, 11));
            if (jury.isEmpty()) lines.add(new Line("Composition non renseignee.", false, 10));
            else jury.forEach(member -> lines.add(new Line(member, false, 10)));
            lines.add(new Line("", false, 10));
            lines.add(new Line("Emplacements reserves aux signatures du jury", false, 10));
            lines.add(new Line("President : ____________________    Examinateur : ____________________", false, 10));
            lines.add(new Line("Rapporteur : ___________________    Encadrant : _____________________", false, 10));
        } else {
            lines.add(new Line("a soutenu son projet de fin d'etudes le " + d.getDefenseDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ".", false, 11));
            lines.add(new Line("", false, 10));
            lines.add(new Line("Document genere le " + LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + " - non signe.", false, 9));
        }
        lines.add(new Line("Document genere par PGDI. Il ne comporte aucune signature ni certification electronique.", false, 8));
        return render(lines);
    }

    private byte[] render(List<Line> lines) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            PDPageContentStream stream = new PDPageContentStream(document, page);
            float y = 790;
            for (Line line : lines) {
                PDType1Font font = line.bold ? BOLD : REGULAR;
                float size = line.size;
                List<String> wrapped = wrap(line.text, font, size, 490);
                for (String part : wrapped) {
                    if (y < 55) {
                        stream.close(); page = new PDPage(PDRectangle.A4); document.addPage(page);
                        stream = new PDPageContentStream(document, page); y = 790;
                    }
                    if (!part.isEmpty()) {
                        stream.beginText(); stream.setFont(font, size); stream.newLineAtOffset(52, y);
                        stream.showText(pdfSafe(part)); stream.endText();
                    }
                    y -= Math.max(16, size + 7);
                }
                y -= 4;
            }
            stream.close();
            document.save(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible de générer le document PDF de soutenance.", ex);
        }
    }

    private List<String> wrap(String text, PDType1Font font, float size, float maxWidth) throws IOException {
        if (text == null || text.isBlank()) return List.of("");
        List<String> output = new ArrayList<>(); StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (font.getStringWidth(pdfSafe(word)) * size / 1000 > maxWidth) {
                if (!line.isEmpty()) { output.add(line.toString()); line.setLength(0); }
                for (char c : word.toCharArray()) {
                    String part = line.toString() + c;
                    if (font.getStringWidth(pdfSafe(part)) * size / 1000 > maxWidth && !line.isEmpty()) {
                        output.add(line.toString()); line.setLength(0);
                    }
                    line.append(c);
                }
                output.add(line.toString()); line.setLength(0);
            } else if (font.getStringWidth(pdfSafe(candidate)) * size / 1000 > maxWidth && !line.isEmpty()) {
                output.add(line.toString()); line = new StringBuilder(word);
            } else line = new StringBuilder(candidate);
        }
        if (!line.isEmpty()) output.add(line.toString());
        return output;
    }

    private String pdfSafe(String value) {
        // Standard-14 Helvetica uses WinAnsi. Keep French Latin accents and replace unsupported glyphs.
        String normalized = Normalizer.normalize(safe(value), Normalizer.Form.NFC).replace('\u2014', '-').replace('\u2013', '-').replace('\u2019', '\'');
        StringBuilder result = new StringBuilder();
        for (char c : normalized.toCharArray()) result.append(c <= 0xFF ? c : '?');
        return result.toString();
    }
    private String safe(String value) { return value == null ? "" : value; }
    private record Line(String text, boolean bold, float size) { }
}
