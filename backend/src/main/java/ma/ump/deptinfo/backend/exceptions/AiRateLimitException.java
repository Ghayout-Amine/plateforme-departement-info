package ma.ump.deptinfo.backend.exceptions;

/** PGDI2026-105 : trop de demandes IA pour un même utilisateur sur la fenêtre glissante (HTTP 429). */
public class AiRateLimitException extends RuntimeException {

    public AiRateLimitException(String message) {
        super(message);
    }
}
