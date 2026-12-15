import { Component, computed, input, output, inject } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../services/auth.service';

export interface NavItem {
  label: string;
  route: string;
  icon:
    | 'dashboard'
    | 'home'
    | 'news'
    | 'filieres'
    | 'contact'
    | 'teachers'
    | 'students'
    | 'rooms'
    | 'groups'
    | 'enrollments'
    | 'stages'
    | 'users'
    | 'calendar'
    | 'exams'
    | 'briefcase'
    | 'resources'
    | 'grades'
    | 'absences'
    | 'star';
  exact?: boolean;
}

export interface NavSection {
  title: string;
  items: NavItem[];
}

// PGDI2026-97 : barre latérale structurée par rôle pour l'espace connecté
@Component({
  selector: 'app-sidebar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './sidebar.html',
  styleUrl: './sidebar.css'
})
export class Sidebar {
  protected readonly auth = inject(AuthService);

  readonly collapsed = input(false);
  readonly mobileOpen = input(false);
  readonly closeMobile = output<void>();

  readonly sections = computed<NavSection[]>(() => {
    const role = this.auth.currentRole();
    const isManager = role === 'ADMIN' || role === 'CHEF_DEPARTEMENT';
    const generalItems: NavItem[] = [
      { label: 'Tableau de bord', route: '/dashboard', icon: 'dashboard' },
      { label: 'Accueil', route: '/', icon: 'home', exact: true },
      { label: 'Actualités & Veille', route: '/actualites', icon: 'news' },
      { label: 'Filières', route: '/filieres', icon: 'filieres' },
    ];
    if (!isManager) {
      generalItems.push({ label: 'Contact', route: '/contact', icon: 'contact', exact: true });
    }
    const list: NavSection[] = [
      {
        title: 'Général',
        items: generalItems
      }
    ];

    if (role === 'ADMIN' || role === 'CHEF_DEPARTEMENT') {
      list.push({
        title: 'Gestion Département',
        items: [
          { label: 'Enseignants', route: '/teachers', icon: 'teachers' },
          { label: 'Étudiants', route: '/students', icon: 'students' },
          { label: 'Salles', route: '/salles', icon: 'rooms' },
          { label: 'Groupes', route: '/groupes', icon: 'groups' },
          { label: 'Inscriptions', route: '/inscriptions', icon: 'enrollments' },
          { label: 'Gestion Département', route: '/admin/gestion-departement', icon: 'filieres' },
          { label: 'Ressources pédagogiques', route: '/ressources', icon: 'resources' },
          { label: 'Stages / PFE', route: '/stages/validation', icon: 'stages' },
          { label: 'Utilisateurs', route: '/admin/users', icon: 'users' },
          // PGDI2026-99 : messages du formulaire de contact
          { label: 'Messages reçus', route: '/contact/messages', icon: 'contact' }
        ]
      });
    }

    if (role === 'ENSEIGNANT') {
      list.push({
        title: 'Espace Enseignant',
        items: [
          { label: 'Saisie des notes', route: '/grades', icon: 'grades' },
          { label: 'Gestion des absences', route: '/absences', icon: 'absences' },
          { label: 'Ressources pédagogiques', route: '/ressources', icon: 'resources' },
          // PGDI2026-100 : PFE encadrés et soutenances
          { label: 'Mes encadrements', route: '/stages/encadrements', icon: 'stages' }
        ]
      });
    }

    if (role === 'ETUDIANT') {
      list.push({
        title: 'Mon Parcours',
        items: [
          { label: 'Mes notes', route: '/grades', icon: 'grades' },
          { label: 'Mes absences', route: '/absences', icon: 'absences' },
          { label: 'Ressources pédagogiques', route: '/ressources', icon: 'resources' },
          { label: 'Mon stage / PFE', route: '/stages', icon: 'stages', exact: true },
          // PGDI2026-102 : favoris et suivi des candidatures
          { label: 'Mes candidatures', route: '/stages/candidatures', icon: 'star' }
        ]
      });
    }

    list.push({
      title: 'Pédagogie & Carrière',
      items: [
        { label: 'Emploi du temps', route: '/emploi-du-temps', icon: 'calendar' },
        { label: 'Examens', route: '/examens', icon: 'exams' },
        { label: 'Offres de stage', route: '/stages/offres', icon: 'briefcase' }
      ]
    });

    return list;
  });

  onNavigate(): void {
    this.closeMobile.emit();
  }
}
