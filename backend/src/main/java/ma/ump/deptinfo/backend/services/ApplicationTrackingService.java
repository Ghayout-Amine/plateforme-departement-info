package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.ApplicationTrackingRequestDTO;
import ma.ump.deptinfo.backend.dtos.ApplicationTrackingResponseDTO;
import ma.ump.deptinfo.backend.dtos.ApplicationTrackingUpdateDTO;
import ma.ump.deptinfo.backend.entities.ApplicationStatus;
import ma.ump.deptinfo.backend.entities.ApplicationTracking;
import ma.ump.deptinfo.backend.entities.Student;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.ApplicationTrackingRepository;
import ma.ump.deptinfo.backend.repositories.StudentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/**
 * PGDI2026-102 (US67) : favoris d'offres de stage et suivi des candidatures de l'étudiant connecté.
 * <ul>
 *   <li>une offre n'est enregistrée qu'une fois par étudiant (même lien) : un deuxième ajout renvoie l'existante ;</li>
 *   <li>passer à « Postulé » ou au-delà fixe la date de candidature (une seule fois) ; revenir à « À voir » l'efface ;</li>
 *   <li>un étudiant ne voit et ne modifie que ses propres suivis (sinon 404, sans révéler leur existence).</li>
 * </ul>
 */
@Service
@Transactional
public class ApplicationTrackingService {

    static final int MAX_PER_STUDENT = 300;
    static final String NO_COMPANY = "Entreprise non précisée";

    private final ApplicationTrackingRepository trackingRepository;
    private final StudentRepository studentRepository;
    private final Clock clock;

    @Autowired
    public ApplicationTrackingService(ApplicationTrackingRepository trackingRepository, StudentRepository studentRepository) {
        this(trackingRepository, studentRepository, Clock.systemDefaultZone());
    }

    ApplicationTrackingService(ApplicationTrackingRepository trackingRepository, StudentRepository studentRepository, Clock clock) {
        this.trackingRepository = trackingRepository;
        this.studentRepository = studentRepository;
        this.clock = clock;
    }

    /** Résultat d'un ajout : created = false si l'offre était déjà enregistrée. */
    public record AddResult(ApplicationTrackingResponseDTO tracking, boolean created) {
    }

    @Transactional(readOnly = true)
    public List<ApplicationTrackingResponseDTO> getMine(String email, ApplicationStatus status) {
        Student student = currentStudent(email);
        List<ApplicationTracking> list = status == null
                ? trackingRepository.findByStudentIdOrderByUpdatedAtDesc(student.getId())
                : trackingRepository.findByStudentIdAndStatusOrderByUpdatedAtDesc(student.getId(), status);
        return list.stream().map(ApplicationTrackingResponseDTO::from).toList();
    }

    public AddResult add(String email, ApplicationTrackingRequestDTO dto) {
        Student student = currentStudent(email);
        String url = cleanUrl(dto.url());

        if (url != null) {
            var existing = trackingRepository.findByStudentIdAndOfferUrl(student.getId(), url);
            if (existing.isPresent()) {
                ApplicationTracking t = existing.get();
                // « J'ai postulé » sur une offre déjà en favori : on fait avancer le suivi au lieu de refuser
                if (dto.status() != null && dto.status().isApplied() && !t.getStatus().isApplied()) {
                    applyStatus(t, dto.status());
                }
                return new AddResult(ApplicationTrackingResponseDTO.from(t), false);
            }
        }
        if (trackingRepository.countByStudentId(student.getId()) >= MAX_PER_STUDENT) {
            throw new BadRequestException("Limite de " + MAX_PER_STUDENT + " offres suivies atteinte : supprimez d'anciennes offres.");
        }

        ApplicationTracking t = new ApplicationTracking();
        t.setStudent(student);
        t.setPositionTitle(dto.title().trim());
        t.setCompanyName(blankToNull(dto.company()) == null ? NO_COMPANY : dto.company().trim());
        t.setLocation(blankToNull(dto.location()));
        t.setOfferUrl(url);
        t.setSource(blankToNull(dto.source()) != null ? dto.source().trim() : (url == null ? "Manuel" : "Externe"));
        t.setExternalId(blankToNull(dto.externalId()));
        t.setSnippet(blankToNull(dto.snippet()));
        t.setPostedDate(parseDate(dto.postedDate()));
        t.setNotes(blankToNull(dto.notes()));
        applyStatus(t, dto.status() == null ? ApplicationStatus.TO_REVIEW : dto.status());
        return new AddResult(ApplicationTrackingResponseDTO.from(trackingRepository.save(t)), true);
    }

    public ApplicationTrackingResponseDTO update(String email, Long id, ApplicationTrackingUpdateDTO dto) {
        ApplicationTracking t = owned(email, id);
        if (dto.status() != null) applyStatus(t, dto.status());
        if (dto.notes() != null) t.setNotes(blankToNull(dto.notes()));
        if (Boolean.TRUE.equals(dto.clearNextStep())) {
            t.setNextStepAt(null);
        } else if (dto.nextStepAt() != null) {
            t.setNextStepAt(dto.nextStepAt());
        }
        return ApplicationTrackingResponseDTO.from(trackingRepository.save(t));
    }

    public void delete(String email, Long id) {
        trackingRepository.delete(owned(email, id));
    }

    // ---------- règles ----------

    void applyStatus(ApplicationTracking t, ApplicationStatus status) {
        t.setStatus(status);
        if (!status.isApplied()) {
            t.setAppliedAt(null);
        } else if (t.getAppliedAt() == null) {
            t.setAppliedAt(LocalDate.now(clock));
        }
    }

    private ApplicationTracking owned(String email, Long id) {
        Student student = currentStudent(email);
        return trackingRepository.findByIdAndStudentId(id, student.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Offre suivie introuvable : " + id));
    }

    private Student currentStudent(String email) {
        return studentRepository.findByUserEmail(email)
                .orElseThrow(() -> new BadRequestException("Aucun profil étudiant n'est associé à ce compte."));
    }

    /** Lien http(s) uniquement (jamais de « javascript: ») ; null si vide. */
    static String cleanUrl(String url) {
        String u = blankToNull(url);
        if (u == null) return null;
        if (!u.toLowerCase(Locale.ROOT).matches("https?://\\S+")) {
            throw new BadRequestException("Le lien de l'offre doit commencer par http:// ou https://");
        }
        return u;
    }

    static LocalDate parseDate(String value) {
        String v = blankToNull(value);
        if (v == null || v.length() < 10) return null;
        try {
            return LocalDate.parse(v.substring(0, 10));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
