package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.ModuleCoursRequestDTO;
import ma.ump.deptinfo.backend.dtos.ModuleCoursResponseDTO;
import ma.ump.deptinfo.backend.entities.Filiere;
import ma.ump.deptinfo.backend.entities.ModuleCours;
import ma.ump.deptinfo.backend.entities.Role;
import ma.ump.deptinfo.backend.entities.User;
import ma.ump.deptinfo.backend.exceptions.ConflictException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.FiliereRepository;
import ma.ump.deptinfo.backend.repositories.ModuleCoursRepository;
import ma.ump.deptinfo.backend.repositories.UserRepository;
import ma.ump.deptinfo.backend.repositories.GradeRepository;
import ma.ump.deptinfo.backend.repositories.AbsenceRepository;
import ma.ump.deptinfo.backend.repositories.ResourceRepository;
import ma.ump.deptinfo.backend.repositories.PlanningRepository;
import ma.ump.deptinfo.backend.repositories.ExamenRepository;
import ma.ump.deptinfo.backend.repositories.TeacherRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
public class ModuleCoursService {

    private final ModuleCoursRepository moduleCoursRepository;
    private final FiliereRepository filiereRepository;
    private final UserRepository userRepository;
    private final GradeRepository gradeRepository;
    private final AbsenceRepository absenceRepository;
    private final ResourceRepository resourceRepository;
    private final PlanningRepository planningRepository;
    private final ExamenRepository examenRepository;
    private final TeacherRepository teacherRepository;

    public ModuleCoursService(ModuleCoursRepository moduleCoursRepository,
                              FiliereRepository filiereRepository,
                              UserRepository userRepository,
                              GradeRepository gradeRepository,
                              AbsenceRepository absenceRepository,
                              ResourceRepository resourceRepository,
                              PlanningRepository planningRepository,
                              ExamenRepository examenRepository,
                              TeacherRepository teacherRepository) {
        this.moduleCoursRepository = moduleCoursRepository;
        this.filiereRepository = filiereRepository;
        this.userRepository = userRepository;
        this.gradeRepository = gradeRepository;
        this.absenceRepository = absenceRepository;
        this.resourceRepository = resourceRepository;
        this.planningRepository = planningRepository;
        this.examenRepository = examenRepository;
        this.teacherRepository = teacherRepository;
    }

    // Récupérer tous les modules
    public List<ModuleCoursResponseDTO> getAllModules() {
        return moduleCoursRepository.findAll().stream()
                .map(this::toResponseDTO)
                .collect(Collectors.toList());
    }

    // Récupérer les modules d'une filière spécifique
    public List<ModuleCoursResponseDTO> getModulesByFiliereId(Long filiereId) {
        if (!filiereRepository.existsById(filiereId)) {
            throw new ResourceNotFoundException("Filière introuvable avec l'id : " + filiereId);
        }
        return moduleCoursRepository.findByFiliereId(filiereId).stream()
                .map(this::toResponseDTO)
                .collect(Collectors.toList());
    }

    // Récupérer un module par son identifiant
    public ModuleCoursResponseDTO getModuleById(Long id) {
        ModuleCours module = moduleCoursRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Module introuvable avec l'id : " + id));
        return toResponseDTO(module);
    }

    // Créer un nouveau module
    public ModuleCoursResponseDTO createModule(ModuleCoursRequestDTO dto) {
        if (moduleCoursRepository.findByCode(dto.getCode()).isPresent()) {
            throw new ConflictException("Un module avec ce code existe déjà : " + dto.getCode());
        }

        Filiere filiere = filiereRepository.findById(dto.getFiliereId())
                .orElseThrow(() -> new ResourceNotFoundException("Filière introuvable avec l'id : " + dto.getFiliereId()));

        ModuleCours module = new ModuleCours();
        module.setCode(dto.getCode());
        module.setNom(dto.getNom());
        module.setSemestre(dto.getSemestre());
        module.setVolumeHoraire(dto.getVolumeHoraire());
        module.setFiliere(filiere);

        if (dto.getEnseignantId() != null) {
            module.setEnseignant(requireActiveTeacher(dto.getEnseignantId()));
        }

        ModuleCours saved = moduleCoursRepository.save(module);
        return toResponseDTO(saved);
    }

    // Mettre à jour un module existant
    public ModuleCoursResponseDTO updateModule(Long id, ModuleCoursRequestDTO dto) {
        ModuleCours module = moduleCoursRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Module introuvable avec l'id : " + id));

        moduleCoursRepository.findByCode(dto.getCode()).ifPresent(existing -> {
            if (!existing.getId().equals(id)) {
                throw new ConflictException("Un autre module utilise déjà le code : " + dto.getCode());
            }
        });

        Filiere filiere = filiereRepository.findById(dto.getFiliereId())
                .orElseThrow(() -> new ResourceNotFoundException("Filière introuvable avec l'id : " + dto.getFiliereId()));

        module.setCode(dto.getCode());
        module.setNom(dto.getNom());
        module.setSemestre(dto.getSemestre());
        module.setVolumeHoraire(dto.getVolumeHoraire());
        module.setFiliere(filiere);

        if (dto.getEnseignantId() != null) {
            module.setEnseignant(requireActiveTeacher(dto.getEnseignantId()));
        } else {
            module.setEnseignant(null);
        }

        ModuleCours updated = moduleCoursRepository.save(module);
        return toResponseDTO(updated);
    }

    private User requireActiveTeacher(Long userId) {
        User teacher = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Enseignant introuvable avec l'id : " + userId));
        if (teacher.getRole() != Role.ENSEIGNANT || !Boolean.TRUE.equals(teacher.getEnabled())
                || teacher.getDeletedAt() != null || !teacherRepository.existsByUserId(userId)) {
            throw new ConflictException("L'affectation doit viser un compte enseignant actif.");
        }
        return teacher;
    }

    // Supprimer un module
    public void deleteModule(Long id) {
        if (!moduleCoursRepository.existsById(id)) {
            throw new ResourceNotFoundException("Module introuvable avec l'id : " + id);
        }
        if (gradeRepository.existsByModuleId(id) || absenceRepository.existsByModuleId(id)
                || resourceRepository.existsByModuleId(id) || planningRepository.existsByModuleId(id)
                || examenRepository.existsByModuleId(id)) {
            throw new ConflictException("Impossible de supprimer un module utilisé par des notes, absences, ressources, séances ou examens.");
        }
        moduleCoursRepository.deleteById(id);
    }

    // Méthode de conversion entité -> DTO de réponse
    private ModuleCoursResponseDTO toResponseDTO(ModuleCours module) {
        Long ensId = null;
        String ensNom = null;

        if (module.getEnseignant() != null) {
            ensId = module.getEnseignant().getId();
            ensNom = module.getEnseignant().getFirstName() + " " + module.getEnseignant().getLastName();
        }

        return new ModuleCoursResponseDTO(
                module.getId(),
                module.getCode(),
                module.getNom(),
                module.getSemestre(),
                module.getVolumeHoraire(),
                module.getFiliere().getId(),
                module.getFiliere().getCode(),
                module.getFiliere().getNom(),
                ensId,
                ensNom,
                module.getCreatedAt()
        );
    }
}
