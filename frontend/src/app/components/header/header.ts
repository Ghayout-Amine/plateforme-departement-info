import { Location } from '@angular/common';
import { Component, computed, inject, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive } from '@angular/router';
import { filter, map } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { NotificationBell } from '../notification-bell/notification-bell';

const ROLE_LABELS: Record<string, string> = {
  ADMIN: 'Administrateur',
  CHEF_DEPARTEMENT: 'Chef de département',
  ENSEIGNANT: 'Enseignant',
  ETUDIANT: 'Étudiant'
};

@Component({
  imports: [RouterLink, RouterLinkActive, NotificationBell],
  selector: 'app-header',
  styleUrl: './header.css',
  templateUrl: './header.html',
})
export class Header {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly location = inject(Location);

  readonly toggleSidebar = output<void>();
  readonly publicMenuOpen = signal(false);
  private navDepth = 0;

  private readonly currentUrl = toSignal(
    this.router.events.pipe(
      filter((e): e is NavigationEnd => e instanceof NavigationEnd),
      map((e) => {
        this.navDepth++;
        return e.urlAfterRedirects;
      })
    ),
    { initialValue: this.router.url }
  );

  // Bouton Retour visible dans l'espace connecté dès qu'on quitte le tableau de bord
  readonly showBack = computed(() => {
    const clean = (this.currentUrl() || '/').split('?')[0];
    return clean !== '/dashboard' && clean !== '/';
  });

  readonly isLoginPage = computed(() => (this.currentUrl() || '/').split('?')[0] === '/login');

  readonly roleLabel = computed(() => {
    const role = this.auth.currentRole();
    return role ? (ROLE_LABELS[role] ?? role) : '';
  });

  readonly userInitials = computed(() => {
    const user = this.auth.currentUser();
    if (!user) return 'U';
    return `${user.firstName?.charAt(0) ?? ''}${user.lastName?.charAt(0) ?? ''}`.toUpperCase() || 'U';
  });

  goBack(): void {
    if (this.navDepth > 0) {
      this.location.back();
    } else {
      this.router.navigateByUrl(this.auth.isLoggedIn() ? '/dashboard' : '/');
    }
  }

  togglePublicMenu(): void {
    this.publicMenuOpen.update(v => !v);
  }

  closePublicMenu(): void {
    this.publicMenuOpen.set(false);
  }
}
