package ma.ump.deptinfo.backend.entities;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * PGDI2026-106 : notification in-app adressée à un seul utilisateur.
 * Une notification est « non lue » tant que readAt est vide.
 */
@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notifications_recipient_created", columnList = "recipient_id, created_at")
})
public class Notification extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationType type;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 500)
    private String message;

    // Route Angular vers la page concernée (ex. /stages) ; facultatif
    @Column(length = 200)
    private String link;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    public Notification() {
    }

    public Notification(User recipient, NotificationType type, String title, String message, String link) {
        this.recipient = recipient;
        this.type = type;
        this.title = title;
        this.message = message;
        this.link = link;
    }

    public boolean isRead() {
        return readAt != null;
    }

    public void markRead() {
        if (readAt == null) {
            readAt = LocalDateTime.now();
        }
    }

    public User getRecipient() { return recipient; }
    public NotificationType getType() { return type; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getLink() { return link; }
    public LocalDateTime getReadAt() { return readAt; }
}
