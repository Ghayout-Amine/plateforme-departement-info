package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.entities.Filiere;
import ma.ump.deptinfo.backend.exceptions.ConflictException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import ma.ump.deptinfo.backend.repositories.EnrollmentRepository;
import ma.ump.deptinfo.backend.repositories.FiliereRepository;
import ma.ump.deptinfo.backend.repositories.GroupeRepository;
import ma.ump.deptinfo.backend.repositories.ModuleCoursRepository;
import ma.ump.deptinfo.backend.repositories.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FiliereServiceTest {
    @Mock private FiliereRepository filieres;
    @Mock private UserRepository users;
    @Mock private ModuleCoursRepository modules;
    @Mock private GroupeRepository groups;
    @Mock private EnrollmentRepository enrollments;
    @InjectMocks private FiliereService service;

    @Test
    void deleteRejectsUnknownFiliereAndProtectsGroupsAndEnrollments() {
        assertThrows(ResourceNotFoundException.class, () -> service.deleteFiliere(9L));
        when(filieres.existsById(3L)).thenReturn(true);
        when(modules.existsByFiliereId(3L)).thenReturn(false);
        when(groups.existsByFiliereId(3L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.deleteFiliere(3L));
        verify(filieres, never()).deleteById(3L);
    }

    @Test
    void deleteRemovesOnlyAnUnusedFiliere() {
        when(filieres.existsById(3L)).thenReturn(true);
        when(modules.existsByFiliereId(3L)).thenReturn(false);
        when(groups.existsByFiliereId(3L)).thenReturn(false);
        when(enrollments.existsByFiliereId(3L)).thenReturn(false);

        service.deleteFiliere(3L);
        verify(filieres).deleteById(3L);
    }
}
