import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { BarreFiltres } from './barre-filtres';

@Component({
  imports: [BarreFiltres, MatFormFieldModule, MatInputModule],
  template: `<app-barre-filtres
    [decompte]="decompte()"
    [actif]="actif()"
    (effacer)="effaces = effaces + 1"
  >
    <mat-form-field>
      <mat-label>Rechercher</mat-label>
      <input matInput id="champ" />
    </mat-form-field>
  </app-barre-filtres>`,
})
class Hote {
  readonly decompte = signal('12 sujets');
  readonly actif = signal(false);
  effaces = 0;
}

function creer() {
  const fixture = TestBed.createComponent(Hote);
  fixture.detectChanges();
  const e: HTMLElement = fixture.nativeElement.querySelector('app-barre-filtres');
  return { fixture, e };
}

describe('BarreFiltres', () => {
  it('place les champs projetés puis le décompte, annoncé aux lecteurs d’écran', () => {
    const { e } = creer();
    expect(e.querySelector('.champs #champ')).not.toBeNull();
    const decompte = e.querySelector('.decompte')!;
    expect(decompte.textContent).toBe('12 sujets');
    expect(decompte.getAttribute('role')).toBe('status');
    expect(decompte.getAttribute('aria-live')).toBe('polite');
  });

  it('garde le libellé visible : champs en apparence « outline » (WCAG 3.3.2)', () => {
    const { e } = creer();
    const champ = e.querySelector('mat-form-field')!;
    expect(champ.classList).toContain('mat-form-field-appearance-outline');
    expect(champ.querySelector('label')?.textContent).toContain('Rechercher');
  });

  it('ne propose « Effacer les filtres » que si un filtre est actif', () => {
    const { fixture, e } = creer();
    expect(e.querySelector('.effacer')).toBeNull();
    fixture.componentInstance.actif.set(true);
    fixture.detectChanges();
    const bouton = e.querySelector<HTMLButtonElement>('.effacer')!;
    expect(bouton.textContent).toContain('Effacer les filtres');
    expect(bouton.querySelector('mat-icon')?.getAttribute('aria-hidden')).toBe('true');
    bouton.click();
    expect(fixture.componentInstance.effaces).toBe(1);
  });

  it('met à jour le décompte', () => {
    const { fixture, e } = creer();
    fixture.componentInstance.decompte.set('Recherche…');
    fixture.detectChanges();
    expect(e.querySelector('.decompte')?.textContent).toBe('Recherche…');
  });
});
