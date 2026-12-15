import { Component, OnDestroy, OnInit, computed, inject } from '@angular/core';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { Subscription, filter } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { NotificationService } from '../../services/notification.service';

// PGDI2026-106 : cloche de la Topbar avec badge des notifications non lues.
// Rafraîchie à l'ouverture, à chaque navigation et toutes les 30 secondes (alertes quasi temps réel).
@Component({
  selector: 'app-notification-bell',
  imports: [RouterLink],
  templateUrl: './notification-bell.html',
  styleUrl: './notification-bell.css',
})
export class NotificationBell implements OnInit, OnDestroy {
  private readonly auth = inject(AuthService);
  private readonly notifications = inject(NotificationService);
  private readonly router = inject(Router);

  static readonly POLL_MS = 30_000;

  private timer: ReturnType<typeof setInterval> | null = null;
  private navSub?: Subscription;

  readonly count = this.notifications.unreadCount;
  readonly badge = computed(() => (this.count() > 99 ? '99+' : String(this.count())));
  readonly label = computed(() =>
    this.count() > 0
      ? `Notifications : ${this.count()} non lue${this.count() > 1 ? 's' : ''}`
      : 'Notifications : aucune non lue'
  );

  ngOnInit(): void {
    this.safeRefresh();
    this.timer = setInterval(() => this.safeRefresh(), NotificationBell.POLL_MS);
    this.navSub = this.router.events
      .pipe(filter((e) => e instanceof NavigationEnd))
      .subscribe(() => this.safeRefresh());
  }

  private safeRefresh(): void {
    if (this.auth.isLoggedIn()) {
      this.notifications.refreshUnread();
    }
  }

  ngOnDestroy(): void {
    if (this.timer) {
      clearInterval(this.timer);
    }
    this.navSub?.unsubscribe();
    this.notifications.reset();
  }
}
