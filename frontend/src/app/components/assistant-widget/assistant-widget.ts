import {
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  signal,
  viewChild
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Subscription } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { AssistantService } from '../../services/assistant.service';
import { aiErrorMessage } from '../../services/ai-advisor.service';
import { ChatEntry, ChatTurn } from '../../models/assistant.model';
import { FALLBACK_SUGGESTIONS, ReplyBlock, formatReply } from '../../utils/assistant-format';

const ROLE_LABELS: Record<string, string> = {
  ETUDIANT: 'Étudiant',
  ENSEIGNANT: 'Enseignant',
  CHEF_DEPARTEMENT: 'Chef de département',
  ADMIN: 'Administration'
};

// Assistant PGDI (agent IA n°1) : bulle flottante présente sur toutes les pages une fois connecté.
// L'historique reste en mémoire (pas de stockage navigateur) et est vidé quand l'utilisateur change.
@Component({
  selector: 'app-assistant-widget',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './assistant-widget.html',
  styleUrl: './assistant-widget.css'
})
export class AssistantWidget {
  static readonly MAX_LENGTH = 1000;
  static readonly HISTORY_SIZE = 8;

  private readonly auth = inject(AuthService);
  private readonly assistant = inject(AssistantService);

  private readonly messagesBox = viewChild<ElementRef<HTMLElement>>('messagesBox');
  private readonly input = viewChild<ElementRef<HTMLTextAreaElement>>('chatInput');

  readonly maxLength = AssistantWidget.MAX_LENGTH;
  readonly open = signal(false);
  readonly entries = signal<ChatEntry[]>([]);
  readonly sending = signal(false);
  readonly suggestions = signal<string[]>([]);
  readonly capabilities = signal<string[]>([]);
  readonly configured = signal(true);
  readonly unread = signal(false);
  draft = '';

  readonly firstName = computed(() => this.auth.currentUser()?.firstName ?? '');
  readonly roleLabel = computed(() => ROLE_LABELS[this.auth.currentRole() ?? ''] ?? '');

  private nextId = 1;
  private profileLoadedFor: string | null = null;
  private pending: Subscription | null = null;
  private readonly formatted = new Map<number, ReplyBlock[]>();

  constructor() {
    // Changement d'utilisateur (déconnexion puis autre compte) : on repart d'une conversation vide
    effect(() => {
      const email = this.auth.currentUser()?.email ?? null;
      if (email !== this.profileLoadedFor) {
        this.reset();
        this.profileLoadedFor = null;
      }
    });
    inject(DestroyRef).onDestroy(() => this.pending?.unsubscribe());
  }

  toggle(): void {
    if (this.open()) {
      this.close();
    } else {
      this.open.set(true);
      this.unread.set(false);
      this.loadProfile();
      setTimeout(() => this.input()?.nativeElement.focus(), 180);
      this.scrollToEnd();
    }
  }

  close(): void {
    this.open.set(false);
  }

  onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      this.send();
    } else if (event.key === 'Escape') {
      this.close();
    }
  }

  ask(question: string): void {
    this.draft = question;
    this.send();
  }

  send(): void {
    const message = this.draft.trim();
    if (!message || this.sending()) return;
    if (message.length > this.maxLength) return;

    const history = this.history();
    this.push({ role: 'user', content: message });
    this.draft = '';
    this.sending.set(true);
    this.scrollToEnd();

    this.pending = this.assistant.chat(message, history).subscribe({
      next: response => {
        this.sending.set(false);
        this.push({ role: 'assistant', content: response.reply, toolsUsed: response.toolsUsed ?? [] });
        if (!this.open()) this.unread.set(true);
        this.scrollToEnd();
      },
      error: err => {
        this.sending.set(false);
        this.push({ role: 'assistant', content: aiErrorMessage(err), error: true });
        this.scrollToEnd();
      }
    });
  }

  /** Renvoie la dernière question après une erreur. */
  retry(): void {
    const list = this.entries();
    const lastUser = [...list].reverse().find(e => e.role === 'user');
    if (!lastUser || this.sending()) return;
    this.entries.set(list.filter(e => !e.error && e.id !== lastUser.id));
    this.draft = lastUser.content;
    this.send();
  }

  clear(): void {
    this.pending?.unsubscribe();
    this.sending.set(false);
    this.entries.set([]);
    this.formatted.clear();
  }

  blocks(entry: ChatEntry): ReplyBlock[] {
    let blocks = this.formatted.get(entry.id);
    if (!blocks) {
      blocks = formatReply(entry.content);
      this.formatted.set(entry.id, blocks);
    }
    return blocks;
  }

  /** Les derniers échanges réussis, renvoyés au serveur pour garder le fil de la conversation. */
  history(): ChatTurn[] {
    return this.entries()
      .filter(e => !e.error)
      .slice(-AssistantWidget.HISTORY_SIZE)
      .map(e => ({ role: e.role, content: e.content }));
  }

  private push(entry: Omit<ChatEntry, 'id'>): void {
    this.entries.update(list => [...list, { ...entry, id: this.nextId++ }]);
  }

  private loadProfile(): void {
    const email = this.auth.currentUser()?.email ?? null;
    if (!email || this.profileLoadedFor === email) return;
    this.profileLoadedFor = email;
    this.suggestions.set(FALLBACK_SUGGESTIONS[this.auth.currentRole() ?? ''] ?? []);
    this.assistant.profile().subscribe({
      next: profile => {
        this.configured.set(profile.configured);
        this.capabilities.set(profile.capabilities ?? []);
        if (profile.suggestions?.length) this.suggestions.set(profile.suggestions);
      },
      error: () => this.capabilities.set([])
    });
  }

  private reset(): void {
    this.clear();
    this.open.set(false);
    this.unread.set(false);
    this.suggestions.set([]);
    this.capabilities.set([]);
    this.configured.set(true);
  }

  private scrollToEnd(): void {
    setTimeout(() => {
      const box = this.messagesBox()?.nativeElement;
      if (box) box.scrollTop = box.scrollHeight;
    });
  }
}
