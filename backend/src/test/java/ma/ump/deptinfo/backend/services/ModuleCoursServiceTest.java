package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.dtos.ModuleCoursRequestDTO;
import ma.ump.deptinfo.backend.entities.Filiere;
import ma.ump.deptinfo.backend.entities.ModuleCours;
import ma.ump.deptinfo.backend.entities.Role;
import ma.ump.deptinfo.backend.entities.User;
import ma.ump.deptinfo.backend.exceptions.ConflictException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ModuleCoursServiceTest {
    @Mock private ModuleCoursRepository modules;
    @Mock private FiliereRepository filieres;
    @Mock private UserRepository users;
    @Mock private GradeRepository grades;
    @Mock private AbsenceRepository absences;
    @Mock private ResourceRepository resources;
    @Mock private PlanningRepository plannings;
    @Mock private ExamenRepository examens;
    @Mock private TeacherRepository teachers;
    private ModuleCoursService service;

    @BeforeEach
    void setUp() {
        service = new ModuleCoursService(modules, filieres, users, grades, absences, resources, plannings, examens, teachers);
    }

    @Test
    void assignsOnlyAnActiveTeacherAccount() {
        Filiere filiere = new Filiere(); filiere.setId(3L); filiere.setCode("M1"); filiere.setNom("Master Informatique");
        User teacher = new User(); teacher.setId(7L); teacher.setRole(Role.ENSEIGNANT); teacher.setEnabled(true);
        teacher.setFirstName("Samir"); teacher.setLastName("El Amrani");
        when(modules.findByCode("BD101")).thenReturn(Optional.empty());
        when(filieres.findById(3L)).thenReturn(Optional.of(filiere));
        when(users.findById(7L)).thenReturn(Optional.of(teacher));
        when(teachers.existsByUserId(7L)).thenReturn(true);
        when(modules.save(any(ModuleCours.class))).thenAnswer(invocation -> {
            ModuleCours module = invocation.getArgument(0);
            module.setId(5L);
            return module;
        });

        var response = service.createModule(new ModuleCoursRequestDTO("BD101", "Bases de données", "S1", 36, 3L, 7L));

        assertEquals(7L, response.getEnseignantId());
        assertEquals("Samir El Amrani", response.getEnseignantNomComplet());
    }

    @Test
    void rejectsExistingUserWithoutActiveTeacherProfile() {
        when(modules.findByCode("BD101")).thenReturn(Optional.empty());
        when(filieres.findById(3L)).thenReturn(Optional.of(new Filiere()));
        User student = new User(); student.setRole(Role.ETUDIANT); student.setEnabled(true);
        when(users.findById(7L)).thenReturn(Optional.of(student));

        assertThrows(ConflictException.class, () -> service.createModule(
                new ModuleCoursRequestDTO("BD101", "Bases de données", "S1", 36, 3L, 7L)));
        verify(modules, never()).save(any());
    }

    @Test
    void rejectsMissingTeacherAndPreservesModulesWithGrades() {
        when(modules.findByCode("BD101")).thenReturn(Optional.empty());
        when(filieres.findById(3L)).thenReturn(Optional.of(new Filiere()));
        when(users.findById(7L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.createModule(
                new ModuleCoursRequestDTO("BD101", "Bases de données", "S1", 36, 3L, 7L)));

        when(modules.existsById(5L)).thenReturn(true);
        when(grades.existsByModuleId(5L)).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.deleteModule(5L));
        verify(modules, never()).deleteById(5L);
    }
}
