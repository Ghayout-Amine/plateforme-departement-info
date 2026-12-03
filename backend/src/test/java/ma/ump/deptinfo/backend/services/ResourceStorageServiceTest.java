package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class ResourceStorageServiceTest {
    @TempDir Path tempDir;
    private ResourceStorageService storage;

    @BeforeEach void setUp() {
        storage = new ResourceStorageService();
        ReflectionTestUtils.setField(storage, "configuredDirectory", tempDir.toString());
    }

    @Test void storesPdfWithGeneratedUuidAndLoadsIt() throws Exception {
        byte[] pdf = "%PDF-1.7\ncontent".getBytes(StandardCharsets.US_ASCII);
        var stored = storage.store(new MockMultipartFile("file", "../../cours.pdf", "text/plain", pdf));
        assertTrue(stored.key().matches("[0-9a-f-]{36}\\.pdf"));
        assertEquals("cours.pdf", stored.originalName());
        assertEquals("application/pdf", stored.mediaType());
        assertArrayEquals(pdf, storage.load(stored.key()));
        assertTrue(Files.exists(tempDir.resolve(stored.key())));
        storage.deleteQuietly(stored.key());
        assertFalse(Files.exists(tempDir.resolve(stored.key())));
    }

    @Test void rejectsEmptyUnsupportedAndForgedFiles() {
        assertThrows(BadRequestException.class, () -> storage.store(new MockMultipartFile("file", "vide.pdf", "application/pdf", new byte[0])));
        assertThrows(BadRequestException.class, () -> storage.store(new MockMultipartFile("file", "script.exe", "application/pdf", "%PDF-".getBytes(StandardCharsets.US_ASCII))));
        assertThrows(BadRequestException.class, () -> storage.store(new MockMultipartFile("file", "fake.pdf", "application/pdf", "not a PDF".getBytes(StandardCharsets.UTF_8))));
    }

    @Test void rejectsOversizedContentAndPathTraversalKeys() {
        byte[] tooLarge = new byte[5 * 1024 * 1024 + 1];
        assertThrows(BadRequestException.class, () -> storage.store(new MockMultipartFile("file", "large.txt", "text/plain", tooLarge)));
        assertThrows(ResourceNotFoundException.class, () -> storage.load("../../secrets.pdf"));
        storage.deleteQuietly("../../secrets.pdf");
    }

    @Test void storesZipArchiveAndRejectsForgedZip() throws Exception {
        byte[] zip = new byte[]{'P', 'K', 3, 4, 0, 0};
        var stored = storage.store(new MockMultipartFile("file", "tp_support.zip", "application/zip", zip));
        assertTrue(stored.key().matches("[0-9a-f-]{36}\\.zip"));
        assertEquals("application/zip", stored.mediaType());
        assertArrayEquals(zip, storage.load(stored.key()));
        assertThrows(BadRequestException.class,
                () -> storage.store(new MockMultipartFile("file", "fake.zip", "application/zip", "not a zip".getBytes(StandardCharsets.UTF_8))));
    }
}
