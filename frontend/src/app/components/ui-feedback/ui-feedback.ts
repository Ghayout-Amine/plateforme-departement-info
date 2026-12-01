import { Component, HostListener, inject } from '@angular/core';
import { UiFeedbackService } from '../../services/ui-feedback.service';

@Component({
  selector: 'app-ui-feedback',
  standalone: true,
  templateUrl: './ui-feedback.html',
  styleUrl: './ui-feedback.css'
})
export class UiFeedbackHost {
  protected readonly ui = inject(UiFeedbackService);

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.ui.pendingConfirm()) {
      this.ui.resolveConfirm(false);
    }
  }
}
