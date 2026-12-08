package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.DefenseRequestDTO;
import ma.ump.deptinfo.backend.dtos.DefenseResponseDTO;
import ma.ump.deptinfo.backend.dtos.DefenseResultDTO;
import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ConflictException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Soutenances des PFE (PGDI2026-100, US58/US59).
 * Le département (ADMIN, CHEF_DEPARTEMENT) planifie la soutenance d'un PFE en cours (date, heure,
 * salle ou lien, jury) puis saisit la note finale : le PFE passe alors à COMPLETED.
 * L'étudiant, l'encadrant et les membres du jury peuvent consulter la soutenance.
 */
@Service
@Transactional
public class DefenseService {

    private final DefenseRepository defenseRepository;
    private final DefenseJuryMemberRepository juryRepository;
    private final InternshipRepository internshipRepository;
    private final InternshipSupervisorRepository supervisorRepository;
    private final TeacherRepository teacherRepository;
    private final SalleRepository salleRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    public DefenseService(DefenseRepository defenseRepository,
                          DefenseJuryMemberRepository juryRepository,
                          InternshipRepository internshipRepository,
                          InternshipSupervisorRepository supervisorRepository,
                          TeacherRepository teacherRepository,
                          SalleRepository salleRepository,
                          UserRepository userRepository,
                          NotificationService notificationService) {
        this.defenseRepository = defenseRepository;
        this.juryRepository = juryRepository;
        this.internshipRepository = internshipRepository;
        this.supervisorRepository = supervisorRepository;
        this.teacherRepository = teacherRepository;
        this.salleRepository = salleRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    // ---------- département ----------

    /** Planifie (ou replanifie) la soutenance d'un PFE en cours. */
    public DefenseResponseDTO schedule(Long internshipId, DefenseRequestDTO dto) {
        Internship internship = findInternship(internshipId);
        if (internship.getInternshipType() != InternshipType.PFE) {
            throw new BadRequestException("Seul un PFE peut avoir une soutenance");
        }
        if (internship.getStatus() != InternshipStatus.IN_PROGRESS) {
            throw new ConflictException("Le PFE doit être en cours (encadrant affecté) pour planifier la soutenance (statut : "
                    + internship.getStatus() + ")");
        }
        InternshipSupervisor supervisor = supervisorRepository
                .findFirstByInternshipIdAndSupervisorRole(internshipId, SupervisorRole.MAIN)
                .orElseThrow(() -> new ConflictException("Affectez d'abord un encadrant académique à ce PFE"));

        Defense defense = defenseRepository.findByInternshipId(internshipId).orElse(null);
        if (defense != null && defense.getStatus() == DefenseStatus.DONE) {
            throw new ConflictException("La soutenance a déjà eu lieu : la note finale est saisie");
        }

        if (dto.getDefenseDate().isBefore(LocalDate.now())) {
            throw new BadRequestException("La date de soutenance ne peut pas être dans le passé");
        }
        if (!dto.getEndTime().isAfter(dto.getStartTime())) {
            throw new BadRequestException("L'heure de fin doit être après l'heure de début");
        }

        Salle salle = null;
        String link = null;
        if (dto.getMode() == DefenseMode.ONSITE) {
            if (dto.getSalleId() == null) {
                throw new BadRequestException("Choisissez la salle de la soutenance");
            }
            salle = salleRepository.findById(dto.getSalleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Salle introuvable avec l'id : " + dto.getSalleId()));
            if (!salle.isActive()) {
                throw new BadRequestException("Cette salle est hors service");
            }
            if (defenseRepository.existsRoomConflict(salle.getId(), dto.getDefenseDate(),
                    dto.getStartTime(), dto.getEndTime(), internshipId)) {
                throw new ConflictException("Cette salle est déjà réservée pour une soutenance à ce créneau");
            }
        } else {
            link = dto.getMeetingLink() == null ? null : dto.getMeetingLink().trim();
            if (link == null || link.isEmpty()) {
                throw new BadRequestException("Indiquez le lien de visioconférence");
            }
            validateMeetingUrl(link);
        }

        List<JuryMemberPick> picks = validateJury(dto, supervisor.getTeacher());
        checkTeacherAvailability(supervisor.getTeacher(), dto, internshipId);
        for (JuryMemberPick pick : picks) {
            checkTeacherAvailability(pick.teacher(), dto, internshipId);
        }

        if (defense == null) {
            defense = new Defense();
            defense.setInternship(internship);
        }
        defense.plan(dto.getDefenseDate(), dto.getStartTime(), dto.getEndTime(), dto.getMode(), salle, link);
        defense = defenseRepository.save(defense);

        // Le jury est remplacé en bloc (replanification)
        juryRepository.deleteByDefenseId(defense.getId());
        juryRepository.flush();
        for (JuryMemberPick pick : picks) {
            juryRepository.save(new DefenseJuryMember(defense, pick.teacher(), pick.role()));
        }
        juryRepository.save(new DefenseJuryMember(defense, supervisor.getTeacher(), JuryRole.SUPERVISOR));

        // PGDI2026-106 : l'étudiant et le jury sont prévenus
        notificationService.defensePlanned(defense, juryRepository.findByDefenseId(defense.getId()));
        return toResponseDTO(defense);
    }

    /** Saisit la note finale : la soutenance est soutenue et le PFE terminé. */
    public DefenseResponseDTO recordResult(Long internshipId, DefenseResultDTO dto) {
        Internship internship = findInternship(internshipId);
        Defense defense = findDefense(internshipId);
        if (defense.getStatus() != DefenseStatus.PLANNED) {
            throw new ConflictException("La note ne peut être saisie que pour une soutenance planifiée (statut : "
                    + defense.getStatus() + ")");
        }
        if (defense.getDefenseDate().isAfter(LocalDate.now())) {
            throw new ConflictException("La note ne peut être saisie qu'à partir du jour de la soutenance");
        }
        defense.recordResult(dto.getFinalScore().setScale(2, java.math.RoundingMode.HALF_UP));
        internship.setStatus(InternshipStatus.COMPLETED);
        internshipRepository.save(internship);
        return toResponseDTO(defenseRepository.save(defense));
    }

    /** Annule une soutenance planifiée ; le PFE reste en cours et peut être replanifié. */
    public DefenseResponseDTO cancel(Long internshipId) {
        findInternship(internshipId);
        Defense defense = findDefense(internshipId);
        if (defense.getStatus() == DefenseStatus.DONE) {
            throw new ConflictException("Une soutenance déjà soutenue ne peut pas être annulée");
        }
        if (defense.getStatus() == DefenseStatus.CANCELLED) {
            throw new ConflictException("Cette soutenance est déjà annulée");
        }
        defense.cancel();
        Defense saved = defenseRepository.save(defense);
        // PGDI2026-106 : l'étudiant et le jury sont prévenus
        notificationService.defenseCancelled(saved, juryRepository.findByDefenseId(saved.getId()));
        return toResponseDTO(saved);
    }

    // ---------- consultation ----------

    @Transactional(readOnly = true)
    public DefenseResponseDTO getDefense(Long internshipId, String email) {
        Internship internship = findInternship(internshipId);
        Defense defense = findDefense(internshipId);
        checkAccess(internship, defense, email);
        return toResponseDTO(defense);
    }

    /** Pour InternshipService : la soutenance (si elle existe) à afficher avec le stage. */
    @Transactional(readOnly = true)
    public Optional<DefenseResponseDTO> findDefenseDto(Long internshipId) {
        return defenseRepository.findByInternshipId(internshipId).map(this::toResponseDTO);
    }

    /** Stages dont l'enseignant fait partie du jury de soutenance (hors soutenances annulées). */
    @Transactional(readOnly = true)
    public List<Internship> findInternshipsAsJury(Long teacherId) {
        return juryRepository.findByTeacherId(teacherId).stream()
                .map(DefenseJuryMember::getDefense)
                .filter(d -> d.getStatus() != DefenseStatus.CANCELLED)
                .map(Defense::getInternship)
                .distinct()
                .toList();
    }

    // ---------- outils ----------

    private static void validateMeetingUrl(String link) {
        try {
            URI uri = URI.create(link);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((!"http".equals(scheme) && !"https".equals(scheme))
                    || uri.getHost() == null || uri.getHost().isBlank()) {
                throw new BadRequestException("Le lien de visioconférence doit commencer par http:// ou https://");
            }
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Le lien de visioconférence n'est pas une URL valide");
        }
    }

    private void checkTeacherAvailability(Teacher teacher, DefenseRequestDTO dto, Long internshipId) {
        if (juryRepository.existsTeacherConflict(teacher.getId(), dto.getDefenseDate(),
                dto.getStartTime(), dto.getEndTime(), internshipId)) {
            String fullName = teacher.getUser().getFirstName() + " " + teacher.getUser().getLastName();
            throw new ConflictException(fullName + " participe déjà à une soutenance sur ce créneau");
        }
    }

    private record JuryMemberPick(Teacher teacher, JuryRole role) {
    }

    /** Jury : au moins 2 enseignants actifs distincts, un seul président, sans l'encadrant (ajouté seul). */
    private List<JuryMemberPick> validateJury(DefenseRequestDTO dto, Teacher supervisorTeacher) {
        if (dto.getJury().size() < 2) {
            throw new BadRequestException("Le jury doit compter au moins 2 membres (en plus de l'encadrant)");
        }
        Set<Long> seen = new HashSet<>();
        int presidents = 0;
        List<JuryMemberPick> picks = new ArrayList<>();
        for (DefenseRequestDTO.JuryMemberRequest m : dto.getJury()) {
            if (m.getRole() == JuryRole.SUPERVISOR) {
                throw new BadRequestException("Le rôle d'encadrant est attribué automatiquement");
            }
            if (!seen.add(m.getTeacherId())) {
                throw new BadRequestException("Un enseignant ne peut apparaître qu'une fois dans le jury");
            }
            if (m.getTeacherId().equals(supervisorTeacher.getId())) {
                throw new BadRequestException("L'encadrant fait déjà partie du jury : ne le choisissez pas à nouveau");
            }
            if (m.getRole() == JuryRole.PRESIDENT) {
                presidents++;
            }
            Teacher teacher = teacherRepository.findById(m.getTeacherId())
                    .orElseThrow(() -> new ResourceNotFoundException("Enseignant introuvable avec l'id : " + m.getTeacherId()));
            User u = teacher.getUser();
            if (u.getRole() != Role.ENSEIGNANT || !Boolean.TRUE.equals(u.getEnabled())) {
                throw new BadRequestException("Chaque membre du jury doit être un enseignant actif");
            }
            picks.add(new JuryMemberPick(teacher, m.getRole()));
        }
        if (presidents != 1) {
            throw new BadRequestException("Le jury doit avoir exactement un président");
        }
        return picks;
    }

    private void checkAccess(Internship internship, Defense defense, String email) {
        User actor = userRepository.findByEmail(email)
                .orElseThrow(() -> new AccessDeniedException("Utilisateur non autorisé"));
        boolean manager = actor.getRole() == Role.ADMIN || actor.getRole() == Role.CHEF_DEPARTEMENT;
        boolean owner = internship.getStudent().getUser().getId().equals(actor.getId());
        boolean juryOrSupervisor = juryRepository.findByDefenseId(defense.getId()).stream()
                .anyMatch(m -> m.getTeacher().getUser().getId().equals(actor.getId()));
        if (!juryOrSupervisor) {
            juryOrSupervisor = supervisorRepository
                    .findFirstByInternshipIdAndSupervisorRole(internship.getId(), SupervisorRole.MAIN)
                    .map(s -> s.getTeacher().getUser().getId().equals(actor.getId()))
                    .orElse(false);
        }
        if (!manager && !owner && !juryOrSupervisor) {
            throw new AccessDeniedException("Accès refusé à cette soutenance");
        }
    }

    private Internship findInternship(Long id) {
        return internshipRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Stage introuvable avec l'id : " + id));
    }

    private Defense findDefense(Long internshipId) {
        return defenseRepository.findByInternshipId(internshipId)
                .orElseThrow(() -> new ResourceNotFoundException("Aucune soutenance pour le stage : " + internshipId));
    }

    private DefenseResponseDTO toResponseDTO(Defense d) {
        DefenseResponseDTO dto = new DefenseResponseDTO();
        dto.setId(d.getId());
        dto.setInternshipId(d.getInternship().getId());
        dto.setDefenseDate(d.getDefenseDate());
        dto.setStartTime(d.getStartTime());
        dto.setEndTime(d.getEndTime());
        dto.setMode(d.getMode());
        dto.setMeetingLink(d.getMeetingLink());
        if (d.getSalle() != null) {
            dto.setSalleId(d.getSalle().getId());
            dto.setSalleName(d.getSalle().getName());
        }
        dto.setFinalScore(d.getFinalScore());
        dto.setMention(d.getMention());
        dto.setStatus(d.getStatus());
        dto.setJury(juryRepository.findByDefenseId(d.getId()).stream()
                .map(m -> new DefenseResponseDTO.JuryMemberResponse(
                        m.getTeacher().getId(),
                        m.getTeacher().getUser().getFirstName() + " " + m.getTeacher().getUser().getLastName(),
                        m.getJuryRole()))
                .toList());
        return dto;
    }
}
