package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.NotificationPageDTO;
import ma.ump.deptinfo.backend.dtos.NotificationResponseDTO;
import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.NotificationRepository;
import ma.ump.deptinfo.backend.repositories.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * PGDI2026-106 : centre de notifications in-app.
 * Lecture : strictement limitée à l'utilisateur connecté (email tiré du JWT).
 * Création : déclenchée par les services métier, dans la même transaction que l'action
 * (pas d'action annulée = pas de notification).
 */
@Service
@Transactional
public class NotificationService {

    static final int MAX_PAGE_SIZE = 50;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(NotificationRepository notificationRepository, UserRepository userRepository) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    // ---------- lecture (utilisateur connecté) ----------

    @Transactional(readOnly = true)
    public NotificationPageDTO getMyNotifications(String email, int page, int size) {
        User user = findUser(email);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        Page<Notification> result = notificationRepository
                .findByRecipientIdOrderByCreatedAtDescIdDesc(user.getId(), PageRequest.of(safePage, safeSize));
        return new NotificationPageDTO(
                result.getContent().stream().map(this::toDTO).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                notificationRepository.countByRecipientIdAndReadAtIsNull(user.getId()));
    }

    @Transactional(readOnly = true)
    public long countUnread(String email) {
        return notificationRepository.countByRecipientIdAndReadAtIsNull(findUser(email).getId());
    }

    public NotificationResponseDTO markRead(Long id, String email) {
        User user = findUser(email);
        // Notification d'un autre utilisateur = introuvable (on ne révèle pas son existence)
        Notification notification = notificationRepository.findByIdAndRecipientId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Notification introuvable avec l'id : " + id));
        notification.markRead();
        return toDTO(notificationRepository.save(notification));
    }

    public int markAllRead(String email) {
        return notificationRepository.markAllRead(findUser(email).getId(), LocalDateTime.now());
    }

    // ---------- déclencheurs (appelés par les services métier) ----------

    /** Soutenance planifiée ou replanifiée : l'étudiant et chaque membre du jury sont prévenus. */
    public void defensePlanned(Defense defense, List<DefenseJuryMember> jury) {
        Internship internship = defense.getInternship();
        String when = "le " + defense.getDefenseDate().format(DATE) + " de "
                + defense.getStartTime().format(TIME) + " à " + defense.getEndTime().format(TIME);
        String where = defense.getMode() == DefenseMode.ONLINE
                ? "en visioconférence"
                : "en salle " + (defense.getSalle() != null ? defense.getSalle().getName() : "à confirmer");

        send(studentUser(internship), NotificationType.DEFENSE_PLANNED,
                "Soutenance de PFE planifiée",
                "Votre soutenance est prévue " + when + ", " + where + ".",
                "/stages");

        String studentName = fullName(studentUser(internship));
        for (DefenseJuryMember member : jury) {
            send(teacherUser(member), NotificationType.DEFENSE_PLANNED,
                    "Soutenance de PFE planifiée",
                    "Vous êtes membre du jury (" + member.getJuryRole() + ") de la soutenance de "
                            + studentName + " " + when + ", " + where + ".",
                    "/stages/encadrements");
        }
    }

    /** Soutenance annulée : l'étudiant et le jury sont prévenus. */
    public void defenseCancelled(Defense defense, List<DefenseJuryMember> jury) {
        Internship internship = defense.getInternship();
        String date = defense.getDefenseDate().format(DATE);

        send(studentUser(internship), NotificationType.DEFENSE_CANCELLED,
                "Soutenance de PFE annulée",
                "Votre soutenance du " + date + " est annulée. Une nouvelle date vous sera communiquée.",
                "/stages");

        String studentName = fullName(studentUser(internship));
        for (DefenseJuryMember member : jury) {
            send(teacherUser(member), NotificationType.DEFENSE_CANCELLED,
                    "Soutenance de PFE annulée",
                    "La soutenance de " + studentName + " prévue le " + date + " est annulée.",
                    "/stages/encadrements");
        }
    }

    /** Convention de stage validée ou refusée par le département. */
    public void agreementDecided(Internship internship) {
        boolean approved = internship.getStatus() == InternshipStatus.VALIDATED;
        String subject = internship.getSubject() == null ? "votre stage" : "« " + internship.getSubject() + " »";
        if (approved) {
            send(studentUser(internship), NotificationType.AGREEMENT_VALIDATED,
                    "Convention de stage validée",
                    "La convention de " + subject + " a été validée par le département.",
                    "/stages");
        } else {
            String reason = internship.getValidationComment();
            send(studentUser(internship), NotificationType.AGREEMENT_REJECTED,
                    "Convention de stage refusée",
                    "La convention de " + subject + " a été refusée"
                            + (reason == null || reason.isBlank() ? "." : " : " + reason),
                    "/stages");
        }
    }

    /** Note publiée : seul l'étudiant concerné est prévenu (la valeur reste dans l'application). */
    public void gradePublished(Grade grade) {
        String module = grade.getModule() == null ? "un module" : grade.getModule().getNom();
        send(grade.getStudent() == null ? null : grade.getStudent().getUser(),
                NotificationType.GRADE_PUBLISHED,
                "Nouvelle note publiée",
                "Une note a été publiée pour le module « " + module + " ».",
                "/grades");
    }

    /** Absence justifiée (justificatif traité par l'enseignant). */
    public void absenceJustified(Absence absence) {
        String module = absence.getModule() == null ? "un module" : absence.getModule().getNom();
        String date = absence.getDate() == null ? "" : " du " + absence.getDate().format(DATE);
        send(absence.getStudent() == null ? null : absence.getStudent().getUser(),
                NotificationType.ABSENCE_JUSTIFIED,
                "Justificatif d'absence traité",
                "Votre absence" + date + " (module « " + module + " ») a été justifiée.",
                "/absences");
    }

    /** Annonce urgente : tous les comptes actifs sont prévenus, sauf son auteur. */
    public void urgentAnnouncement(Announcement announcement) {
        Long authorId = announcement.getAuthor() == null ? null : announcement.getAuthor().getId();
        List<Notification> batch = userRepository.findByEnabled(true).stream()
                .filter(u -> u.getDeletedAt() == null)
                .filter(u -> !Objects.equals(u.getId(), authorId))
                .map(u -> new Notification(u, NotificationType.URGENT_ANNOUNCEMENT,
                        "Annonce urgente", truncate(announcement.getTitle(), 150), "/actualites"))
                .toList();
        notificationRepository.saveAll(batch);
    }

    // ---------- utilitaires ----------

    private void send(User recipient, NotificationType type, String title, String message, String link) {
        if (recipient == null) {
            return; // dossier sans compte lié : rien à notifier
        }
        notificationRepository.save(new Notification(recipient, type, title, truncate(message, 500), link));
    }

    private User studentUser(Internship internship) {
        return internship.getStudent() == null ? null : internship.getStudent().getUser();
    }

    private User teacherUser(DefenseJuryMember member) {
        return member.getTeacher() == null ? null : member.getTeacher().getUser();
    }

    private String fullName(User user) {
        if (user == null) {
            return "l'étudiant";
        }
        return (user.getFirstName() + " " + user.getLastName()).trim();
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable : " + email));
    }

    private NotificationResponseDTO toDTO(Notification n) {
        return new NotificationResponseDTO(n.getId(), n.getType(), n.getTitle(), n.getMessage(),
                n.getLink(), n.isRead(), n.getCreatedAt());
    }
}
