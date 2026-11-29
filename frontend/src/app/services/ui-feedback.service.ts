import { Injectable, signal } from '@angular/core';

export type ToastKind = 'success' | 'error' | 'info';

export interface ToastItem {
  id: number;
  message: string;
  kind: ToastKind;
}

export interface ConfirmOptions {
  title: string;
  message: string;
  confirmText?: string;
  cancelText?: string;
  danger?: boolean;
}

interface PendingConfirm extends ConfirmOptions {
  resolve: (accepted: boolean) => void;
}

// PGDI2026-97 : service global de notifications toast et modales de confirmation (remplace window.alert / confirm)
@Injectable({
  providedIn: 'root'
})
export class UiFeedbackService {
  private nextToastId = 1;
  private readonly pendingConfirmSignal = signal<PendingConfirm | null>(null);
  private readonly toastsSignal = signal<ToastItem[]>([]);

  readonly toasts = this.toastsSignal.asReadonly();
  readonly pendingConfirm = this.pendingConfirmSignal.asReadonly();

  toast(message: string, kind: ToastKind = 'info', durationMs = 4200): void {
    const id = this.nextToastId++;
    this.toastsSignal.update(list => [...list, { id, message, kind }]);
    if (durationMs > 0) {
      setTimeout(() => this.dismissToast(id), durationMs);
    }
  }

  success(message: string): void {
    this.toast(message, 'success');
  }

  error(message: string): void {
    this.toast(message, 'error', 5500);
  }

  dismissToast(id: number): void {
    this.toastsSignal.update(list => list.filter(t => t.id !== id));
  }

  confirm(options: ConfirmOptions): Promise<boolean> {
    const previous = this.pendingConfirmSignal();
    if (previous) {
      previous.resolve(false);
    }
    return new Promise<boolean>(resolve => {
      this.pendingConfirmSignal.set({
        confirmText: options.confirmText ?? 'Confirmer',
        cancelText: options.cancelText ?? 'Annuler',
        danger: options.danger ?? true,
        ...options,
        resolve
      });
    });
  }

  resolveConfirm(accepted: boolean): void {
    const current = this.pendingConfirmSignal();
    this.pendingConfirmSignal.set(null);
    current?.resolve(accepted);
  }
}
