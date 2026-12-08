package ma.ump.deptinfo.backend.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import ma.ump.deptinfo.backend.dtos.NotificationPageDTO;
import ma.ump.deptinfo.backend.dtos.NotificationResponseDTO;
import ma.ump.deptinfo.backend.services.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * PGDI2026-106 : centre de notifications. Tous les rôles connectés y ont accès,
 * mais chacun ne voit et ne modifie que ses propres notifications (utilisateur lu dans le JWT).
 */
@RestController
@RequestMapping("/api/notifications")
@PreAuthorize("isAuthenticated()")
@Tag(name = "Notifications", description = "Alertes in-app de l'utilisateur connecté")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @Operation(summary = "Mes notifications (paginées, plus récentes d'abord)")
    public ResponseEntity<NotificationPageDTO> list(@RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size,
                                                    Authentication authentication) {
        return ResponseEntity.ok(notificationService.getMyNotifications(authentication.getName(), page, size));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Nombre de notifications non lues (badge de la cloche)")
    public ResponseEntity<Map<String, Long>> unreadCount(Authentication authentication) {
        return ResponseEntity.ok(Map.of("count", notificationService.countUnread(authentication.getName())));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Marquer une de mes notifications comme lue")
    public ResponseEntity<NotificationResponseDTO> markRead(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(notificationService.markRead(id, authentication.getName()));
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Marquer toutes mes notifications comme lues")
    public ResponseEntity<Map<String, Integer>> markAllRead(Authentication authentication) {
        return ResponseEntity.ok(Map.of("updated", notificationService.markAllRead(authentication.getName())));
    }
}
