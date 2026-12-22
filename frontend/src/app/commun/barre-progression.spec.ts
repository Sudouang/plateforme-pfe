import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { BarreProgression } from './barre-progression';

@Component({ imports: [BarreProgression], template: '' })
class Hote {}

function rendre(gabarit: string): HTMLElement {
  TestBed.overrideTemplate(Hote, gabarit);
  const fixture = TestBed.createComponent(Hote);
  fixture.detectChanges();
  return fixture.nativeElement.querySelector('app-barre-progression');
}

describe('BarreProgression', () => {
  it('annonce une progressbar avec sa valeur, son maximum, son libellé et son texte', () => {
    const e = rendre(`<app-barre-progression [valeur]="2" [max]="5" libelle="Avancement de Projet A"
      texte="2 jalons validés sur 5" />`);
    const barre = e.querySelector('[role="progressbar"]')!;
    expect(barre.getAttribute('aria-label')).toBe('Avancement de Projet A');
    expect(barre.getAttribute('aria-valuemin')).toBe('0');
    expect(barre.getAttribute('aria-valuemax')).toBe('5');
    expect(barre.getAttribute('aria-valuenow')).toBe('2');
    expect(barre.getAttribute('aria-valuetext')).toBe('2 jalons validés sur 5');
    expect(e.querySelector<HTMLElement>('.rempli')!.style.width).toBe('40%');
  });

  it('écrit la valeur en clair à côté de la barre, pas seulement sa longueur', () => {
    const e = rendre(
      '<app-barre-progression [valeur]="3" [max]="4" libelle="A" texte="3 sur 4" />',
    );
    expect(e.querySelector('.texte')?.textContent).toBe('3 sur 4');
  });

  it('borne le remplissage à 100 %', () => {
    const e = rendre('<app-barre-progression [valeur]="7" [max]="5" libelle="A" />');
    expect(e.querySelector<HTMLElement>('.rempli')!.style.width).toBe('100%');
  });

  it('reste vide quand le maximum est nul', () => {
    const e = rendre('<app-barre-progression [valeur]="0" [max]="0" libelle="A" />');
    expect(e.querySelector<HTMLElement>('.rempli')!.style.width).toBe('0%');
  });

  it('propose un ton neutre pour une catégorie à part (US-67)', () => {
    const e = rendre('<app-barre-progression [valeur]="1" [max]="2" ton="neutre" decoratif />');
    expect(e.classList).toContain('ton-neutre');
  });

  it('se cache aux lecteurs d’écran en mode décoratif', () => {
    const e = rendre('<app-barre-progression [valeur]="4" [max]="8" ton="donnees" decoratif />');
    expect(e.getAttribute('aria-hidden')).toBe('true');
    expect(e.querySelector('[role="progressbar"]')).toBeNull();
    expect(e.classList).toContain('ton-donnees');
  });
});
