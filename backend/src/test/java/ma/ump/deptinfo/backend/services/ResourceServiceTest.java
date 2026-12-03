package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.entities.*;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResourceServiceTest {
    @Mock ResourceRepository resources;
    @Mock ModuleCoursRepository modules;
    @Mock UserRepository users;
    @Mock TeacherRepository teachers;
    @Mock StudentRepository students;
    @Mock EnrollmentRepository enrollments;
    @Mock ResourceStorageService storage;
    ResourceService service;

    @BeforeEach void setUp() { service = new ResourceService(resources, modules, users, teachers, students, enrollments, storage); }

    @Test void teacherCannotDepositIntoAnotherTeachersModule() throws Exception {
        User teacher = user(10L, Role.ENSEIGNANT);
        User owner = user(20L, Role.ENSEIGNANT);
        ModuleCours module = new ModuleCours();
        module.setId(5L);
        module.setEnseignant(owner);
        when(users.findByEmail("teacher@pgdi.test")).thenReturn(Optional.of(teacher));
        when(modules.findById(5L)).thenReturn(Optional.of(module));

        assertThrows(AccessDeniedException.class, () -> service.create("Cours", null, ResourceType.COURSE, 5L,
                true, mock(MultipartFile.class), null, "teacher@pgdi.test"));
        verify(storage, never()).store(any());
        verify(resources, never()).saveAndFlush(any());
    }

    @Test void studentCannotDepositEvenWhenModuleExists() throws Exception {
        when(users.findByEmail("student@pgdi.test")).thenReturn(Optional.of(user(3L, Role.ETUDIANT)));
        assertThrows(AccessDeniedException.class, () -> service.create("Cours", null, ResourceType.COURSE, 1L,
                true, mock(MultipartFile.class), null, "student@pgdi.test"));
        verifyNoInteractions(modules, storage);
    }

    @Test void rejectsInactiveAccountsAndUnknownModules() throws Exception {
        User inactive = user(8L, Role.ENSEIGNANT);
        inactive.setEnabled(false);
        when(users.findByEmail("inactive@pgdi.test")).thenReturn(Optional.of(inactive));
        assertThrows(AccessDeniedException.class, () -> service.create("Cours", null, ResourceType.COURSE, 1L,
                true, mock(MultipartFile.class), null, "inactive@pgdi.test"));

        when(users.findByEmail("active@pgdi.test")).thenReturn(Optional.of(user(9L, Role.CHEF_DEPARTEMENT)));
        when(modules.findById(404L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.create("Cours", null, ResourceType.COURSE, 404L,
                true, null, "https://example.org", "active@pgdi.test"));
    }

    @Test void studentsListOnlyServerFilteredPublishedResourcesForCurrentEnrollment() {
        when(users.findByEmail("student@pgdi.test")).thenReturn(Optional.of(user(3L, Role.ETUDIANT)));
        Student student = mock(Student.class);
        when(student.getId()).thenReturn(33L);
        when(students.findByUserEmail("student@pgdi.test")).thenReturn(Optional.of(student));
        when(resources.findAccessibleToStudent(eq(33L), eq(7L), eq(ResourceType.TD), anyList())).thenReturn(List.of());

        assertTrue(service.list(7L, ResourceType.TD, "student@pgdi.test").isEmpty());
        verify(resources).findAccessibleToStudent(eq(33L), eq(7L), eq(ResourceType.TD),
                eq(List.of(EnrollmentStatus.ACTIVE, EnrollmentStatus.REPEATING)));
    }

    private static User user(Long id, Role role) {
        User user = new User(); user.setId(id); user.setRole(role); user.setEmail("user@pgdi.test"); user.setEnabled(true); return user;
    }
}
