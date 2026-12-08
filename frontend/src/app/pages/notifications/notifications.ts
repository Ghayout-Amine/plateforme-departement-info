import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { Router } from '@angular/router';
import { NotificationService } from '../../services/notification.service';
import { UiFeedbackService } from '../../services/ui-feedback.service';
import {
  AppNotification,
  NOTIFICATION_ALERT_TYPES,
  NOTIFICATION_TYPE_LABELS,
  NotificationPage,
} from '../../models/notification.model';

// PGDI2026-106 : page /notifications. Chaque utilisateur ne voit que ses notifications (filtrage serveur par JWT).
@Component({
  selector: 'app-notifications',
  imports: [DatePipe],
  templateUrl: './notifications.html',
  styleUrl: './notifications.css',
})
export class Notifications implements OnInit {
  private readonly service = inject(NotificationService);
  private readonly router = inject(Router);
  private readonly ui = inject(UiFeedbackService);

  readonly typeLabels = NOTIFICATION_TYPE_LABELS;
  readonly pageSize = 15;

  readonly result = signal<NotificationPage | null>(null);
  readonly loading = signal(true);
  readonly failed = signal(false);
  readonly unreadCount = this.service.unreadCount;

  ngOnInit(): void {
    this.load(0);
  }

  load(page: number): void {
    this.loading.set(true);
    this.failed.set(false);
    this.service.list(page, this.pageSize).subscribe({
      next: (res) => {
        this.result.set(res);
        this.loading.set(false);
      },
      error: () => {
        this.failed.set(true);
        this.loading.set(false);
      },
    });
  }

  isAlert(n: AppNotification): boolean {
    return NOTIFICATION_ALERT_TYPES.includes(n.type);
  }

  // Clic : marque lue, puis ouvre la page concernée (seulement un lien interne)
  open(n: AppNotification): void {
    const go = () => {
      if (n.link && n.link.startsWith('/')) {
        this.router.navigateByUrl(n.link);
      }
    };
    if (n.read) {
      go();
      return;
    }
    this.service.markRead(n.id).subscribe({
      next: () => {
        this.markLocally(n.id);
        go();
      },
      error: () => go(),
    });
  }

  markAllRead(): void {
    this.service.markAllRead().subscribe({
      next: () => {
        this.result.update((r) =>
          r ? { ...r, unreadCount: 0, content: r.content.map((n) => ({ ...n, read: true })) } : r
        );
        this.ui.success('Toutes les notifications sont marquées comme lues.');
      },
      error: () => this.ui.toast('Impossible de marquer les notifications comme lues.', 'error'),
    });
  }

  previous(): void {
    const r = this.result();
    if (r && r.page > 0) {
      this.load(r.page - 1);
    }
  }

  next(): void {
    const r = this.result();
    if (r && r.page + 1 < r.totalPages) {
      this.load(r.page + 1);
    }
  }

  private markLocally(id: number): void {
    this.result.update((r) =>
      r ? { ...r, content: r.content.map((n) => (n.id === id ? { ...n, read: true } : n)) } : r
    );
  }
}
