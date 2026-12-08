import { Component, inject, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { Header } from './components/header/header';
import { Footer } from './components/footer/footer';
import { Sidebar } from './components/sidebar/sidebar';
import { UiFeedbackHost } from './components/ui-feedback/ui-feedback';
import { AssistantWidget } from './components/assistant-widget/assistant-widget';
import { AuthService } from './services/auth.service';

@Component({
  imports: [RouterOutlet, Header, Footer, Sidebar, UiFeedbackHost, AssistantWidget],
  selector: 'app-root',
  styleUrl: './app.css',
  templateUrl: './app.html',
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly title = signal('PGDI 2026');
  protected readonly sidebarCollapsed = signal(
    typeof window !== 'undefined' && window.innerWidth > 768 && window.innerWidth <= 1160
  );
  protected readonly mobileSidebarOpen = signal(false);

  onToggleSidebar(): void {
    if (typeof window !== 'undefined' && window.innerWidth <= 768) {
      this.mobileSidebarOpen.update(v => !v);
    } else {
      this.sidebarCollapsed.update(v => !v);
    }
  }
}
