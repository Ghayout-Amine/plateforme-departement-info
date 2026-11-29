import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { UserRole } from '../../models/auth.model';
import { UiFeedbackService } from '../../services/ui-feedback.service';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './login.html',
  styleUrl: './login.css',
})
export class Login {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly ui = inject(UiFeedbackService);

  readonly error = signal('');
  readonly loading = signal(false);
  readonly showPassword = signal(false);

  readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(6)]],
  });

  togglePassword(): void {
    this.showPassword.update(v => !v);
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.error.set('');
    this.loading.set(true);
    this.auth.login(this.form.getRawValue()).subscribe({
      next: (res) => {
        this.loading.set(false);
        this.ui.success(`Bienvenue, ${res.firstName} ${res.lastName}`);
        this.redirectUser(res.role);
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(
          err.status === 401
            ? 'Email ou mot de passe incorrect.'
            : 'Serveur injoignable. Vérifiez que le backend est démarré.',
        );
      },
    });
  }

  private redirectUser(role?: UserRole): void {
    switch (role) {
      case 'ADMIN':
      case 'CHEF_DEPARTEMENT':
      case 'ENSEIGNANT':
      case 'ETUDIANT':
      default:
        this.router.navigate(['/dashboard']);
        break;
    }
  }
}
