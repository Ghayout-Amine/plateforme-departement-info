package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.entities.AnnouncementMediaType;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * PGDI2026-99 : stockage des images, GIF et vidéos des annonces.
 *
 * Sécurité :
 * - le format est déduit des premiers octets du fichier (signature), jamais du nom ni du Content-Type envoyés ;
 * - formats acceptés : JPEG, PNG, GIF, WebP (5 Mo max) et MP4, WebM (20 Mo max) ; pas de SVG (risque XSS) ;
 * - le fichier est renommé en UUID + extension, le nom d'origine n'est jamais utilisé comme chemin ;
 * - le dossier vient de ANNONCES_MEDIA_DIR (volume Docker persistant) ou de app.actualites.media-dir.
 */
@Service
public class AnnouncementMediaStorageService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AnnouncementMediaStorageService.class);

    static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    static final int MAX_VIDEO_BYTES = 20 * 1024 * 1024;
    static final int MAX_URL_LENGTH = 1000;

    private static final String KEY_PATTERN =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|gif|webp|mp4|webm)";

    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "jpg", "image/jpeg",
            "png", "image/png",
            "gif", "image/gif",
            "webp", "image/webp",
            "mp4", "video/mp4",
            "webm", "video/webm");

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] WEBM = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3};

    @Value("${app.actualites.media-dir:}")
    private String configuredDirectory;

    public record StoredMedia(String key, AnnouncementMediaType type) { }

    public record MediaFile(Path path, String contentType) { }

    public StoredMedia store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Le fichier est obligatoire et ne peut pas être vide.");
        }
        if (file.getSize() > MAX_VIDEO_BYTES) {
            throw new BadRequestException("Le fichier ne doit pas dépasser 20 Mo.");
        }

        byte[] bytes;
        try (InputStream input = file.getInputStream()) {
            bytes = input.readNBytes(MAX_VIDEO_BYTES + 1);
        }
        return store(bytes);
    }

    // Séparée de store(MultipartFile) pour pouvoir être testée sans Spring
    StoredMedia store(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0) {
            throw new BadRequestException("Le fichier ne peut pas être vide.");
        }
        String extension = detectExtension(bytes);
        if (extension == null) {
            throw new BadRequestException(
                    "Format non pris en charge. Images : JPEG, PNG, GIF, WebP. Vidéos : MP4, WebM.");
        }
        AnnouncementMediaType type = typeOf(extension);
        if (type == AnnouncementMediaType.IMAGE && bytes.length > MAX_IMAGE_BYTES) {
            throw new BadRequestException("Une image ne doit pas dépasser 5 Mo.");
        }
        if (bytes.length > MAX_VIDEO_BYTES) {
            throw new BadRequestException("Une vidéo ne doit pas dépasser 20 Mo.");
        }

        String key = UUID.randomUUID() + "." + extension;
        Path dir = directory();
        Path target = dir.resolve(key).normalize();
        if (!dir.equals(target.getParent())) {
            throw new BadRequestException("Chemin de fichier invalide.");
        }
        Files.write(target, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        return new StoredMedia(key, type);
    }

    public MediaFile load(String key) throws IOException {
        Path file = resolveKey(key);
        if (!Files.isRegularFile(file)) {
            throw new ResourceNotFoundException("Média introuvable.");
        }
        String extension = key.substring(key.lastIndexOf('.') + 1);
        return new MediaFile(file, CONTENT_TYPES.get(extension));
    }

    public void deleteQuietly(String key) {
        if (key == null || !key.matches(KEY_PATTERN)) {
            return;
        }
        try {
            Files.deleteIfExists(resolveKey(key));
        } catch (IOException | RuntimeException ex) {
            LOGGER.warn("Impossible de supprimer le média d'annonce {}", key);
        }
    }

    /**
     * Vérifie un lien de média externe : http ou https, hôte présent, pas d'espace, 1000 caractères max.
     * Retourne le lien nettoyé.
     */
    public static String validateExternalUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Le lien du média est vide.");
        }
        String url = raw.trim();
        if (url.length() > MAX_URL_LENGTH) {
            throw new BadRequestException("Le lien du média est limité à " + MAX_URL_LENGTH + " caractères.");
        }
        if (url.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) {
            throw new BadRequestException("Le lien du média ne doit pas contenir d'espace.");
        }
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) {
                throw new BadRequestException("Le lien du média doit commencer par http:// ou https://.");
            }
            if (uri.getHost() == null || uri.getHost().isBlank()) {
                throw new BadRequestException("Le lien du média n'est pas une adresse web valide.");
            }
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Le lien du média n'est pas une adresse web valide.");
        }
        return url;
    }

    // ---------- méthodes utilitaires ----------

    static String detectExtension(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (startsWith(b, PNG, 0)) {
            return "png";
        }
        if (startsWith(b, ascii("GIF87a"), 0) || startsWith(b, ascii("GIF89a"), 0)) {
            return "gif";
        }
        if (startsWith(b, ascii("RIFF"), 0) && startsWith(b, ascii("WEBP"), 8)) {
            return "webp";
        }
        if (startsWith(b, ascii("ftyp"), 4)) {
            return "mp4";
        }
        if (startsWith(b, WEBM, 0)) {
            return "webm";
        }
        return null;
    }

    private static AnnouncementMediaType typeOf(String extension) {
        return extension.equals("mp4") || extension.equals("webm")
                ? AnnouncementMediaType.VIDEO
                : AnnouncementMediaType.IMAGE;
    }

    private static boolean startsWith(byte[] bytes, byte[] signature, int offset) {
        if (bytes.length < offset + signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if (bytes[offset + i] != signature[i]) {
                return false;
            }
        }
        return true;
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private Path resolveKey(String key) throws IOException {
        if (key == null || !key.matches(KEY_PATTERN)) {
            throw new ResourceNotFoundException("Média introuvable.");
        }
        Path dir = directory();
        Path target = dir.resolve(key).normalize();
        if (!dir.equals(target.getParent())) {
            throw new ResourceNotFoundException("Média introuvable.");
        }
        return target;
    }

    private Path directory() throws IOException {
        String env = System.getenv("ANNONCES_MEDIA_DIR");
        String configured = configuredDirectory == null || configuredDirectory.isBlank() ? env : configuredDirectory;
        Path dir = configured == null || configured.isBlank()
                ? Path.of(System.getProperty("user.home", "/app"), ".pgdi", "annonces")
                : Path.of(configured);
        dir = dir.toAbsolutePath().normalize();
        Files.createDirectories(dir);
        return dir;
    }
}
