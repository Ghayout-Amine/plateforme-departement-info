package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.ModuleCoursResponseDTO;
import ma.ump.deptinfo.backend.dtos.ResourceResponseDTO;
import ma.ump.deptinfo.backend.dtos.ResourceUpdateDTO;
import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Objects;

@Service
@Transactional
public class ResourceService {
    private static final List<EnrollmentStatus> CURRENT_STATUSES = List.of(EnrollmentStatus.ACTIVE, EnrollmentStatus.REPEATING);
    private final ResourceRepository resources;
    private final ModuleCoursRepository modules;
    private final UserRepository users;
    private final TeacherRepository teachers;
    private final StudentRepository students;
    private final EnrollmentRepository enrollments;
    private final ResourceStorageService storage;

    public ResourceService(ResourceRepository resources, ModuleCoursRepository modules, UserRepository users,
            TeacherRepository teachers, StudentRepository students, EnrollmentRepository enrollments,
            ResourceStorageService storage) {
        this.resources = resources;
        this.modules = modules;
        this.users = users;
        this.teachers = teachers;
        this.students = students;
        this.enrollments = enrollments;
        this.storage = storage;
    }

    @Transactional(readOnly = true)
    public List<ModuleCoursResponseDTO> getAvailableModules(String email) {
        User actor = requireActiveUser(email);
        List<ModuleCours> available = switch (actor.getRole()) {
            case ADMIN, CHEF_DEPARTEMENT -> modules.findAll();
            case ENSEIGNANT -> modules.findByEnseignantId(actor.getId());
            case ETUDIANT -> {
                Student student = students.findByUserEmail(email)
                        .orElseThrow(() -> new AccessDeniedException("Profil étudiant introuvable."));
                List<Long> filiereIds = enrollments.findCurrentFiliereIds(student.getId(), CURRENT_STATUSES);
                yield filiereIds.stream().flatMap(id -> modules.findByFiliereId(id).stream()).toList();
            }
        };
        return available.stream().map(this::toModuleDto).toList();
    }

    @Transactional(readOnly = true)
    public List<ResourceResponseDTO> list(Long moduleId, ResourceType type, String email) {
        User actor = requireActiveUser(email);
        if (actor.getRole() == Role.ETUDIANT) {
            Student student = students.findByUserEmail(email)
                    .orElseThrow(() -> new AccessDeniedException("Profil étudiant introuvable."));
            return resources.findAccessibleToStudent(student.getId(), moduleId, type, CURRENT_STATUSES)
                    .stream().map(r -> toDto(r, actor)).toList();
        }
        Long teacherUserId = actor.getRole() == Role.ENSEIGNANT ? actor.getId() : null;
        if (teacherUserId != null && moduleId != null) verifyTeacherModule(moduleId, actor);
        return resources.findForTeacherOrManager(moduleId, type, teacherUserId)
                .stream().map(r -> toDto(r, actor)).toList();
    }

    public ResourceResponseDTO create(String title, String description, ResourceType type, Long moduleId,
            boolean published, MultipartFile file, String externalUrl, String email) throws IOException {
        User actor = requireActiveUser(email);
        if (actor.getRole() == Role.ETUDIANT) throw new AccessDeniedException("Dépôt réservé au personnel autorisé.");
        ModuleCours module = modules.findById(moduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Module introuvable."));
        if (actor.getRole() == Role.ENSEIGNANT) verifyTeacherModule(moduleId, actor);
        if (title == null || title.isBlank() || title.trim().length() > 200 || type == null) {
            throw new BadRequestException("Le titre et le type de la ressource sont obligatoires.");
        }
        if (description != null && description.length() > 4000) throw new BadRequestException("La description ne peut pas dépasser 4 000 caractères.");
        boolean hasFile = file != null && !file.isEmpty();
        String normalizedUrl = validateExternalUrl(externalUrl);
        if (hasFile == (normalizedUrl != null)) throw new BadRequestException("Fournissez un seul fichier ou un lien externe.");
        if (normalizedUrl != null && type != ResourceType.LINK && type != ResourceType.VIDEO) {
            throw new BadRequestException("Un lien externe doit être de type LIEN ou VIDÉO.");
        }
        if (hasFile && (type == ResourceType.LINK || type == ResourceType.VIDEO)) {
            throw new BadRequestException("Les types LIEN et VIDÉO utilisent un lien HTTP(S) externe.");
        }

        ResourceStorageService.StoredFile stored = hasFile ? storage.store(file) : null;
        if (stored != null) cleanupAfterRollback(stored.key());
        try {
            Resource resource = new Resource();
            resource.setTitle(title.trim());
            resource.setDescription(blankToNull(description));
            resource.setResourceType(type);
            resource.setModule(module);
            resource.setAuthor(module.getEnseignant() == null ? null : teachers.findByUserId(module.getEnseignant().getId()).orElse(null));
            resource.setUploadedBy(actor);
            resource.setPublished(published);
            resource.setExternalUrl(normalizedUrl);
            if (stored != null) {
                resource.setFileName(stored.originalName());
                resource.setFilePath(stored.key());
                resource.setMimeType(stored.mediaType());
                resource.setFileSize(stored.size());
            }
            Resource saved = resources.saveAndFlush(resource);
            return toDto(saved, actor);
        } catch (RuntimeException ex) {
            if (stored != null) storage.deleteQuietly(stored.key());
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public ResourceResponseDTO getOne(Long id, String email) {
        User actor = requireActiveUser(email);
        return toDto(findAccessible(id, email), actor);
    }

    @Transactional(readOnly = true)
    public ResourceStorageService.StoredFile download(Long id, String email) throws IOException {
        Resource resource = findAccessible(id, email);
        if (resource.getFilePath() == null) throw new ResourceNotFoundException("Cette ressource est un lien externe et ne contient pas de fichier.");
        return new ResourceStorageService.StoredFile(resource.getFilePath(), resource.getFileName(), resource.getMimeType(), resource.getFileSize());
    }

    @Transactional(readOnly = true)
    public byte[] readFile(String key) throws IOException { return storage.load(key); }

    public ResourceResponseDTO update(Long id, ResourceUpdateDTO dto, String email) {
        User actor = requireActiveUser(email);
        Resource resource = resources.findDetailedById(id).orElseThrow(() -> new ResourceNotFoundException("Ressource introuvable."));
        authorizeManage(resource, actor);
        if (dto.title().length() > 200 || (dto.description() != null && dto.description().length() > 4000)) {
            throw new BadRequestException("Titre ou description trop long.");
        }
        resource.setTitle(dto.title().trim());
        resource.setDescription(blankToNull(dto.description()));
        resource.setResourceType(dto.type());
        resource.setPublished(dto.published());
        return toDto(resources.save(resource), actor);
    }

    public void delete(Long id, String email) {
        User actor = requireActiveUser(email);
        Resource resource = resources.findDetailedById(id).orElseThrow(() -> new ResourceNotFoundException("Ressource introuvable."));
        authorizeManage(resource, actor);
        String key = resource.getFilePath();
        resources.delete(resource);
        resources.flush();
        if (key != null) {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCommit() { storage.deleteQuietly(key); }
                });
            } else storage.deleteQuietly(key);
        }
    }

    private Resource findAccessible(Long id, String email) {
        User actor = requireActiveUser(email);
        Resource resource = resources.findDetailedById(id).orElseThrow(() -> new ResourceNotFoundException("Ressource introuvable."));
        if (actor.getRole() == Role.ADMIN || actor.getRole() == Role.CHEF_DEPARTEMENT) return resource;
        if (actor.getRole() == Role.ENSEIGNANT) {
            if (resource.getModule().getEnseignant() != null && Objects.equals(resource.getModule().getEnseignant().getId(), actor.getId())) return resource;
        } else if (actor.getRole() == Role.ETUDIANT && resource.isPublished()) {
            Student student = students.findByUserEmail(email).orElse(null);
            if (student != null && enrollments.findCurrentFiliereIds(student.getId(), CURRENT_STATUSES)
                    .contains(resource.getModule().getFiliere().getId())) return resource;
        }
        throw new ResourceNotFoundException("Ressource introuvable.");
    }

    private void authorizeManage(Resource resource, User actor) {
        if (actor.getRole() == Role.ADMIN || actor.getRole() == Role.CHEF_DEPARTEMENT) return;
        if (actor.getRole() == Role.ENSEIGNANT && Objects.equals(resource.getUploadedBy().getId(), actor.getId())) return;
        throw new AccessDeniedException("Vous ne pouvez modifier que vos propres ressources.");
    }

    private ModuleCours verifyTeacherModule(Long moduleId, User actor) {
        ModuleCours module = modules.findById(moduleId).orElseThrow(() -> new ResourceNotFoundException("Module introuvable."));
        if (actor.getRole() != Role.ENSEIGNANT || module.getEnseignant() == null || !Objects.equals(module.getEnseignant().getId(), actor.getId())) {
            throw new AccessDeniedException("Vous n'êtes pas affecté à ce module.");
        }
        return module;
    }

    private User requireActiveUser(String email) {
        if (email == null || email.isBlank()) throw new AccessDeniedException("Authentification requise.");
        User user = users.findByEmail(email).orElseThrow(() -> new AccessDeniedException("Utilisateur non autorisé."));
        if (!Boolean.TRUE.equals(user.getEnabled()) || user.getDeletedAt() != null || user.getRole() == null) {
            throw new AccessDeniedException("Compte inactif.");
        }
        return user;
    }

    private String validateExternalUrl(String value) {
        if (value == null || value.isBlank()) return null;
        if (value.length() > 500) throw new BadRequestException("Le lien externe est trop long.");
        try {
            URI uri = URI.create(value.trim());
            if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null || uri.getUserInfo() != null) throw new IllegalArgumentException();
            return uri.toASCIIString();
        } catch (IllegalArgumentException ex) { throw new BadRequestException("Le lien doit être une URL HTTP ou HTTPS valide."); }
    }

    private void cleanupAfterRollback(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) storage.deleteQuietly(key);
            }
        });
    }

    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private ResourceResponseDTO toDto(Resource r, User actor) {
        ModuleCours m = r.getModule();
        User uploader = r.getUploadedBy();
        return new ResourceResponseDTO(r.getId(), r.getTitle(), r.getDescription(), r.getResourceType(),
                m.getId(), m.getCode(), m.getNom(), r.getFileName(), r.getMimeType(), r.getFileSize(),
                r.getExternalUrl(), r.isPublished(), actor.getRole() == Role.ADMIN || actor.getRole() == Role.CHEF_DEPARTEMENT
                        || (actor.getRole() == Role.ENSEIGNANT && Objects.equals(uploader.getId(), actor.getId())),
                uploader.getFirstName() + " " + uploader.getLastName(), r.getCreatedAt());
    }

    private ModuleCoursResponseDTO toModuleDto(ModuleCours m) {
        User assigned = m.getEnseignant();
        return new ModuleCoursResponseDTO(m.getId(), m.getCode(), m.getNom(), m.getSemestre(), m.getVolumeHoraire(),
                m.getFiliere().getId(), m.getFiliere().getCode(), m.getFiliere().getNom(),
                assigned == null ? null : assigned.getId(), assigned == null ? null : assigned.getFirstName() + " " + assigned.getLastName(), m.getCreatedAt());
    }
}
