package ma.ump.deptinfo.backend.exceptions;

/** PGDI2026-103 : service IA non configuré ou temporairement indisponible (503). */
public class AiServiceUnavailableException extends RuntimeException {
    public AiServiceUnavailableException(String message) {
        super(message);
    }

    public AiServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
