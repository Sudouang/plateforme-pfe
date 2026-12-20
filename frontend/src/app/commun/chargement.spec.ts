import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Chargement } from './chargement';

@Component({
  imports: [Chargement],
  template: `<app-chargement
    [libelle]="libelle()"
    [variante]="variante()"
    [compact]="compact()"
  />`,
})
class Hote {
  readonly libelle = signal('Chargement…');
  readonly variante = signal<'cercle' | 'barre'>('cercle');
  readonly compact = signal(false);
}

describe('Chargement', () => {
  function rendre(changer: (h: Hote) => void = () => undefined) {
    const fixture = TestBed.createComponent(Hote);
    changer(fixture.componentInstance);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('app-chargement') as HTMLElement;
  }

  it('annonce son libellé aux lecteurs d’écran (role="status")', () => {
    const e = rendre();
    expect(e.getAttribute('role')).toBe('status');
    expect(e.textContent?.trim()).toBe('Chargement…');
    expect(e.querySelector('.libelle')?.classList).not.toContain('cdk-visually-hidden');
  });

  it("masque l'animation aux lecteurs d'écran", () => {
    expect(rendre().querySelector('mat-progress-spinner')?.getAttribute('aria-hidden')).toBe(
      'true',
    );
    const barre = rendre((h) => h.variante.set('barre'));
    expect(barre.querySelector('mat-progress-spinner')).toBeNull();
    expect(barre.querySelector('mat-progress-bar')?.getAttribute('aria-hidden')).toBe('true');
  });

  it('en compact, garde le libellé pour les lecteurs d’écran seulement', () => {
    const e = rendre((h) => {
      h.compact.set(true);
      h.libelle.set('Connexion en cours…');
    });
    expect(e.classList).toContain('compact');
    const libelle = e.querySelector('.libelle')!;
    expect(libelle.textContent).toBe('Connexion en cours…');
    expect(libelle.classList).toContain('cdk-visually-hidden');
  });
});
