package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.entities.AnnouncementMediaType;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/** PGDI2026-99 : stockage sécurisé des médias d'annonces. */
class AnnouncementMediaStorageServiceTest {

    @TempDir
    Path tempDir;

    private AnnouncementMediaStorageService storage;

    @BeforeEach
    void setUp() {
        storage = new AnnouncementMediaStorageService();
        ReflectionTestUtils.setField(storage, "configuredDirectory", tempDir.toString());
    }

    private static byte[] withPadding(byte[] header, int size) {
        return Arrays.copyOf(header, size);
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    @Test
    @DisplayName("Un GIF animé est stocké sous un nom UUID, puis relu et supprimé")
    void storesGifUnderUuidName() throws Exception {
        byte[] gif = withPadding(ascii("GIF89a"), 64);
        var stored = storage.store(new MockMultipartFile("file", "../../affiche.png", "text/html", gif));

        assertTrue(stored.key().matches("[0-9a-f-]{36}\\.gif"), "le format vient du contenu, pas du nom");
        assertEquals(AnnouncementMediaType.IMAGE, stored.type());
        var media = storage.load(stored.key());
        assertEquals("image/gif", media.contentType());
        assertArrayEquals(gif, Files.readAllBytes(media.path()));

        storage.deleteQuietly(stored.key());
        assertFalse(Files.exists(tempDir.resolve(stored.key())));
    }

    @Test
    @DisplayName("Les signatures JPEG, PNG, WebP, MP4 et WebM sont reconnues")
    void detectsSupportedSignatures() {
        assertEquals("jpg", AnnouncementMediaStorageService.detectExtension(
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}));
        assertEquals("png", AnnouncementMediaStorageService.detectExtension(
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0}));
        assertEquals("webp", AnnouncementMediaStorageService.detectExtension(ascii("RIFF\0\0\0\0WEBPVP8 ")));
        assertEquals("mp4", AnnouncementMediaStorageService.detectExtension(ascii("\0\0\0\u0018ftypmp42")));
        assertEquals("webm", AnnouncementMediaStorageService.detectExtension(
                new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0}));
    }

    @Test
    @DisplayName("Une vidéo MP4 est classée VIDEO")
    void storesVideo() throws Exception {
        var stored = storage.store(withPadding(ascii("\0\0\0\u0018ftypisom"), 128));
        assertTrue(stored.key().endsWith(".mp4"));
        assertEquals(AnnouncementMediaType.VIDEO, stored.type());
    }

    @Test
    @DisplayName("Fichier vide, SVG, HTML déguisé et image de plus de 5 Mo sont refusés")
    void rejectsInvalidFiles() {
        assertThrows(BadRequestException.class, () -> storage.store(
                new MockMultipartFile("file", "vide.png", "image/png", new byte[0])));
        assertThrows(BadRequestException.class, () -> storage.store(
                ascii("<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>")));
        assertThrows(BadRequestException.class, () -> storage.store(
                new MockMultipartFile("file", "photo.jpg", "image/jpeg", ascii("<html><script>alert(1)</script>"))));
        assertThrows(BadRequestException.class, () -> storage.store(
                withPadding(ascii("GIF89a"), AnnouncementMediaStorageService.MAX_IMAGE_BYTES + 1)));
    }

    @Test
    @DisplayName("Un nom de fichier qui ne suit pas le format UUID (traversée de dossier) est refusé")
    void rejectsPathTraversal() {
        assertThrows(ResourceNotFoundException.class, () -> storage.load("../application.properties"));
        assertThrows(ResourceNotFoundException.class, () -> storage.load("11111111-2222-3333-4444-555555555555.svg"));
        assertThrows(ResourceNotFoundException.class, () -> storage.load("11111111-2222-3333-4444-555555555555.png"));
    }

    @Test
    @DisplayName("Liens externes : seuls http et https avec un hôte sont acceptés")
    void validatesExternalUrls() {
        assertEquals("https://exemple.ma/affiche.png",
                AnnouncementMediaStorageService.validateExternalUrl("  https://exemple.ma/affiche.png  "));
        assertEquals("http://exemple.ma/video.mp4",
                AnnouncementMediaStorageService.validateExternalUrl("http://exemple.ma/video.mp4"));
        for (String bad : new String[]{"javascript:alert(1)", "data:image/png;base64,AAAA", "ftp://exemple.ma/a.png",
                "https://", "https://exemple.ma/mon fichier.png", "", "https://exemple.ma/" + "a".repeat(1000)}) {
            assertThrows(BadRequestException.class, () -> AnnouncementMediaStorageService.validateExternalUrl(bad), bad);
        }
    }
}
