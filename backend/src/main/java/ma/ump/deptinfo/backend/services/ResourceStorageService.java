package ma.ump.deptinfo.backend.services;

import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import ma.ump.deptinfo.backend.exceptions.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class ResourceStorageService {
    private static final Logger LOGGER = LoggerFactory.getLogger(ResourceStorageService.class);
    private static final String KEY_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(pdf|zip|doc|docx|ppt|pptx|xls|xlsx|txt)";
    private static final Map<String, String> TYPES = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("zip", "application/zip"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("txt", "text/plain"));
    private static final byte[] PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] OLE = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0};
    private static final int MAX_BYTES = 5 * 1024 * 1024;

    @Value("${app.ressources.storage-dir:}")
    private String configuredDirectory;

    @Value("${app.ressources.max-file-size-bytes:5242880}")
    private int maxBytes = MAX_BYTES;

    public record StoredFile(String key, String originalName, String mediaType, long size) { }

    public StoredFile store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) throw new BadRequestException("Le fichier est obligatoire et ne peut pas être vide.");
        if (maxBytes < 1 || maxBytes > MAX_BYTES) throw new IllegalStateException("La taille maximale configurée doit être comprise entre 1 octet et 5 Mo.");
        if (file.getSize() > maxBytes) throw new BadRequestException("Le fichier ne doit pas dépasser 5 Mo.");

        String original = safeOriginalName(file.getOriginalFilename());
        int dot = original.lastIndexOf('.');
        if (dot <= 0 || dot == original.length() - 1) throw new BadRequestException("Format de fichier non pris en charge.");
        String extension = original.substring(dot + 1).toLowerCase(Locale.ROOT);
        String mediaType = TYPES.get(extension);
        if (mediaType == null) throw new BadRequestException("Formats acceptés : PDF, ZIP, Word, PowerPoint, Excel et TXT.");

        byte[] bytes;
        try (InputStream input = file.getInputStream()) {
            bytes = input.readNBytes(maxBytes + 1);
        }
        if (bytes.length == 0) throw new BadRequestException("Le fichier ne peut pas être vide.");
        if (bytes.length > maxBytes) throw new BadRequestException("Le fichier ne doit pas dépasser 5 Mo.");
        validateSignature(extension, bytes);

        String key = UUID.randomUUID() + "." + extension;
        Path target = directory().resolve(key).normalize();
        if (!target.getParent().equals(directory())) throw new BadRequestException("Chemin de fichier invalide.");
        Files.write(target, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        return new StoredFile(key, original, mediaType, bytes.length);
    }

    public byte[] load(String key) throws IOException {
        Path file = resolveKey(key);
        if (!Files.isRegularFile(file) || Files.size(file) > maxBytes) throw new ResourceNotFoundException("Fichier de ressource introuvable.");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] bytes = in.readNBytes(maxBytes + 1);
            if (bytes.length > maxBytes) throw new ResourceNotFoundException("Fichier de ressource introuvable.");
            return bytes;
        }
    }

    public void deleteQuietly(String key) {
        if (key == null || !key.matches(KEY_PATTERN)) return;
        try { Files.deleteIfExists(resolveKey(key)); }
        catch (IOException | RuntimeException ex) { LOGGER.warn("Impossible de supprimer un fichier de ressource stocké."); }
    }

    private Path resolveKey(String key) throws IOException {
        if (key == null || !key.matches(KEY_PATTERN)) {
            throw new ResourceNotFoundException("Fichier de ressource introuvable.");
        }
        Path dir = directory();
        Path target = dir.resolve(key).normalize();
        if (!target.getParent().equals(dir)) throw new ResourceNotFoundException("Fichier de ressource introuvable.");
        return target;
    }

    private Path directory() throws IOException {
        String env = System.getenv("RESSOURCES_DIR");
        String configured = configuredDirectory == null || configuredDirectory.isBlank() ? env : configuredDirectory;
        Path dir = configured == null || configured.isBlank()
                ? Path.of(System.getProperty("user.home", "/app"), ".pgdi", "ressources")
                : Path.of(configured);
        dir = dir.toAbsolutePath().normalize();
        Files.createDirectories(dir);
        return dir;
    }

    private static String safeOriginalName(String name) {
        if (name == null || name.isBlank()) throw new BadRequestException("Le nom du fichier est obligatoire.");
        String normalized = name.replace('\\', '/');
        String base = normalized.substring(normalized.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").trim();
        if (base.isBlank() || base.length() > 255) throw new BadRequestException("Nom de fichier invalide.");
        return base;
    }

    private static void validateSignature(String extension, byte[] bytes) {
        boolean valid = switch (extension) {
            case "pdf" -> startsWith(bytes, PDF);
            case "doc", "ppt", "xls" -> startsWith(bytes, OLE);
            case "docx", "pptx", "xlsx" -> bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 3 && bytes[3] == 4;
            case "zip" -> bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'K'
                    && ((bytes[2] == 3 && bytes[3] == 4) || (bytes[2] == 5 && bytes[3] == 6));
            case "txt" -> validUtf8Text(bytes);
            default -> false;
        };
        if (!valid) throw new BadRequestException("Le contenu du fichier ne correspond pas au format annoncé.");
    }

    private static boolean startsWith(byte[] bytes, byte[] signature) {
        if (bytes.length < signature.length) return false;
        for (int i = 0; i < signature.length; i++) if (bytes[i] != signature[i]) return false;
        return true;
    }

    private static boolean validUtf8Text(byte[] bytes) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
            return text.chars().noneMatch(c -> c == 0);
        } catch (Exception ex) { return false; }
    }
}
