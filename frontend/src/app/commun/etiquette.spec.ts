import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Etiquette, EtatEtiquette } from './etiquette';

@Component({
  imports: [Etiquette],
  template: `<app-etiquette [etat]="etat()" [icone]="icone()">{{ texte() }}</app-etiquette>`,
})
class Hote {
  readonly etat = signal<EtatEtiquette>('neutre');
  readonly icone = signal<string | null>(null);
  readonly texte = signal('Actif');
}

describe('Etiquette', () => {
  function rendre(etat: EtatEtiquette, icone: string | null = null) {
    const fixture = TestBed.createComponent(Hote);
    fixture.componentInstance.etat.set(etat);
    fixture.componentInstance.icone.set(icone);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('app-etiquette') as HTMLElement;
  }

  it.each<[EtatEtiquette, string | null]>([
    ['succes', null],
    ['info', null],
    ['neutre', null],
    ['attention', 'warning'],
    ['danger', 'error'],
  ])("l'état %s garde son texte visible, avec l'icône %s", (etat, icone) => {
    const e = rendre(etat);
    expect(e.getAttribute('data-etat')).toBe(etat);
    expect(e.textContent).toContain('Actif');
    expect(e.querySelector('mat-icon')?.textContent ?? null).toBe(icone);
  });

  it("l'icône est décorative : le lecteur d'écran ne lit que le texte", () => {
    const icone = rendre('danger').querySelector('mat-icon')!;
    expect(icone.getAttribute('aria-hidden')).toBe('true');
  });

  it("une icône explicite remplace celle de l'état ou s'ajoute aux autres", () => {
    expect(rendre('danger', 'block').querySelector('mat-icon')?.textContent).toBe('block');
    expect(rendre('succes', 'check_circle').querySelector('mat-icon')?.textContent).toBe(
      'check_circle',
    );
  });

  it("l'état par défaut est neutre", () => {
    TestBed.overrideTemplate(Hote, '<app-etiquette>Brouillon</app-etiquette>');
    const fixture = TestBed.createComponent(Hote);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-etiquette').getAttribute('data-etat')).toBe(
      'neutre',
    );
  });
});
