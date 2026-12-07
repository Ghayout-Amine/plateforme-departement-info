import { CanActivateFn, Router } from '@angular/router';
import { inject } from '@angular/core';
import { AuthService } from '../services/auth.service';
import { UiFeedbackService } from '../services/ui-feedback.service';

export const departmentAdminGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  if (auth.currentRole() === 'ADMIN' || auth.currentRole() === 'CHEF_DEPARTEMENT') return true;
  inject(UiFeedbackService).error('Accès réservé à l’administration du département.');
  return inject(Router).createUrlTree(['/dashboard']);
};
