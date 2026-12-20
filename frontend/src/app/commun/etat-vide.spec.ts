import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { EtatVide } from './etat-vide';

@Component({ imports: [EtatVide], template: '' })
class Hote {}

function rendre(gabarit: string): HTMLElement {
  TestBed.overrideTemplate(Hote, gabarit);
  const fixture = TestBed.createComponent(Hote);
  fixture.detectChanges();
  return fixture.nativeElement.querySelector('app-etat-vide');
}

describe('EtatVide', () => {
  it('affiche le message avec une icône décorative par défaut', () => {
    const e = rendre('<app-etat-vide>Aucune notification.</app-etat-vide>');
    expect(e.querySelector('.message')?.textContent).toBe('Aucune notification.');
    const icone = e.querySelector('mat-icon')!;
    expect(icone.textContent).toBe('inbox');
    expect(icone.getAttribute('aria-hidden')).toBe('true');
  });

  it("accepte une autre icône et place l'action après le message", () => {
    const e = rendre(`
      <app-etat-vide icone="event">
        Le calendrier n'est pas encore fixé.
        <a action href="/jalons">Fixer les jalons</a>
      </app-etat-vide>`);
    expect(e.querySelector('mat-icon')?.textContent).toBe('event');
    expect(e.querySelector('.message')?.textContent?.trim()).toBe(
      "Le calendrier n'est pas encore fixé.",
    );
    const lien = e.querySelector('.message + a[action]');
    expect(lien?.textContent).toBe('Fixer les jalons');
  });

  it("en compact, n'affiche pas d'icône", () => {
    const e = rendre('<app-etat-vide compact>Aucune filière.</app-etat-vide>');
    expect(e.classList).toContain('compact');
    expect(e.querySelector('mat-icon')).toBeNull();
    expect(e.textContent?.trim()).toBe('Aucune filière.');
  });
});
