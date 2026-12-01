import { Component, computed, inject, output, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../services/auth.service';

const ROLE_LABELS: Record<string, string> = {
  ADMIN: 'Administrateur',
  CHEF_DEPARTEMENT: 'Chef de département',
  ENSEIGNANT: 'Enseignant',
  ETUDIANT: 'Étudiant'
};

@Component({
  imports: [RouterLink, RouterLinkActive],
  selector: 'app-header',
  styleUrl: './header.css',
  templateUrl: './header.html',
})
export class Header {
  protected readonly auth = inject(AuthService);

  readonly toggleSidebar = output<void>();
  readonly publicMenuOpen = signal(false);

  readonly roleLabel = computed(() => {
    const role = this.auth.currentRole();
    return role ? (ROLE_LABELS[role] ?? role) : '';
  });

  readonly userInitials = computed(() => {
    const user = this.auth.currentUser();
    if (!user) return 'U';
    return `${user.firstName?.charAt(0) ?? ''}${user.lastName?.charAt(0) ?? ''}`.toUpperCase() || 'U';
  });

  togglePublicMenu(): void {
    this.publicMenuOpen.update(v => !v);
  }

  closePublicMenu(): void {
    this.publicMenuOpen.set(false);
  }
}
