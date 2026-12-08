package ma.ump.deptinfo.backend.dtos;

import java.util.List;

/** PGDI2026-106 : page de notifications + compteur de non lues (pour le badge). */
public record NotificationPageDTO(
        List<NotificationResponseDTO> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        long unreadCount) {
}
