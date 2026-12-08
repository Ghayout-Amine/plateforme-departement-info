import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { AiPanel } from './ai-panel';

@Component({
  imports: [AiPanel],
  template: `
    <app-ai-panel heading="Résumé" [loading]="loading()" [error]="error()" model="llama-test" [cached]="true"
                  (retry)="retries = retries + 1" (closed)="closed = true">
      <p class="projected">Contenu IA</p>
    </app-ai-panel>`,
})
class Host {
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  retries = 0;
  closed = false;
}

describe('AiPanel (PGDI2026-105)', () => {
  it('affiche le chargement, puis l’erreur avec « Réessayer », puis le contenu et la mention IA', async () => {
    await TestBed.configureTestingModule({ imports: [Host] }).compileComponents();
    const fixture = TestBed.createComponent(Host);
    const el = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
    expect(el.querySelector('.ai-loading')).not.toBeNull();
    expect(el.querySelector('.projected')).toBeNull();

    fixture.componentInstance.loading.set(false);
    fixture.componentInstance.error.set('Service IA indisponible');
    fixture.detectChanges();
    expect(el.textContent).toContain('Service IA indisponible');
    (el.querySelector('.ai-retry') as HTMLButtonElement).click();
    expect(fixture.componentInstance.retries).toBe(1);

    fixture.componentInstance.error.set(null);
    fixture.detectChanges();
    expect(el.querySelector('.projected')?.textContent).toContain('Contenu IA');
    expect(el.querySelector('.ai-foot')?.textContent).toContain('llama-test');
    expect(el.querySelector('.ai-foot')?.textContent).toContain('à vérifier');
    (el.querySelector('.ai-close') as HTMLButtonElement).click();
    expect(fixture.componentInstance.closed).toBe(true);
  });
});
