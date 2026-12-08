package ma.ump.deptinfo.backend.dtos;

import ma.ump.deptinfo.backend.entities.NotificationType;

import java.time.LocalDateTime;

/** PGDI2026-106 : une notification telle qu'affichée dans la cloche et la page /notifications. */
public record NotificationResponseDTO(
        Long id,
        NotificationType type,
        String title,
        String message,
        String link,
        boolean read,
        LocalDateTime createdAt) {
}
