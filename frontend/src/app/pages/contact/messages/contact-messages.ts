import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ContactService } from '../../../services/contact.service';
import { AuthService } from '../../../services/auth.service';
import { UiFeedbackService } from '../../../services/ui-feedback.service';
import {
  CONTACT_STATUS_LABELS,
  ContactMessageStatus,
  ReceivedContactMessage
} from '../../../models/contact.model';

type StatusFilter = 'ALL' | 'NEW' | 'READ';

// PGDI2026-99 : messages reçus via le formulaire de contact public (ADMIN et CHEF_DEPARTEMENT)
@Component({
  selector: 'app-contact-messages',
  standalone: true,
  imports: [DatePipe, RouterLink],
  templateUrl: './contact-messages.html',
  styleUrl: './contact-messages.css'
})
export class ContactMessages implements OnInit {
  static readonly PAGE_SIZE = 10;

  private readonly contactService = inject(ContactService);
  private readonly auth = inject(AuthService);
  private readonly ui = inject(UiFeedbackService);

  readonly statusLabels = CONTACT_STATUS_LABELS;
  readonly filters: { value: StatusFilter; label: string }[] = [
    { value: 'ALL', label: 'Tous' },
    { value: 'NEW', label: 'Non lus' },
    { value: 'READ', label: 'Lus' }
  ];

  readonly canView = computed(() => {
    const role = this.auth.currentRole();
    return this.auth.isLoggedIn() && (role === 'ADMIN' || role === 'CHEF_DEPARTEMENT');
  });

  readonly messages = signal<ReceivedContactMessage[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly filter = signal<StatusFilter>('ALL');
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly totalElements = signal(0);
  readonly unreadCount = signal(0);
  readonly openedId = signal<number | null>(null);
  readonly markingId = signal<number | null>(null);

  ngOnInit(): void {
    if (!this.canView()) {
      this.loading.set(false);
      return;
    }
    this.load();
    this.loadUnreadCount();
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    const status = this.filter() === 'ALL' ? null : (this.filter() as ContactMessageStatus);
    this.contactService.getMessages(status, this.page(), ContactMessages.PAGE_SIZE).subscribe({
      next: page => {
        this.messages.set(page.content);
        this.totalPages.set(page.totalPages);
        this.totalElements.set(page.totalElements);
        this.loading.set(false);
      },
      error: err => {
        this.error.set(this.httpMessage(err, 'Impossible de charger les messages reçus.'));
        this.loading.set(false);
      }
    });
  }

  private loadUnreadCount(): void {
    this.contactService.getMessages('NEW', 0, 1).subscribe({
      next: page => this.unreadCount.set(page.totalElements),
      error: () => this.unreadCount.set(0)
    });
  }

  setFilter(value: StatusFilter): void {
    if (this.filter() === value) return;
    this.filter.set(value);
    this.page.set(0);
    this.openedId.set(null);
    this.load();
  }

  goToPage(page: number): void {
    if (page < 0 || page >= this.totalPages()) return;
    this.page.set(page);
    this.openedId.set(null);
    this.load();
  }

  toggle(m: ReceivedContactMessage): void {
    this.openedId.update(id => (id === m.id ? null : m.id));
  }

  markAsRead(m: ReceivedContactMessage, event?: Event): void {
    event?.stopPropagation();
    this.markingId.set(m.id);
    this.contactService.markAsRead(m.id).subscribe({
      next: updated => {
        this.markingId.set(null);
        this.unreadCount.update(n => Math.max(0, n - 1));
        if (this.filter() === 'NEW') {
          // Dans le filtre « Non lus », le message lu quitte la liste
          this.messages.update(list => list.filter(x => x.id !== m.id));
          this.totalElements.update(n => Math.max(0, n - 1));
        } else {
          this.messages.update(list => list.map(x => (x.id === m.id ? updated : x)));
        }
        this.ui.success('Message marqué comme lu.');
      },
      error: err => {
        this.markingId.set(null);
        this.ui.error(this.httpMessage(err, 'Impossible de marquer ce message comme lu.'));
      }
    });
  }

  replyLink(m: ReceivedContactMessage): string {
    return `mailto:${m.email}?subject=${encodeURIComponent('Re : ' + m.subject)}`;
  }

  private httpMessage(err: any, fallback: string): string {
    if (err?.status === 401) return 'Votre session a expiré. Veuillez vous reconnecter.';
    if (err?.status === 403) return 'Vous ne disposez pas des droits nécessaires.';
    if (err?.error?.message) return err.error.message;
    return fallback;
  }
}
