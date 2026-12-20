import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { EnTeteCarte } from './en-tete-carte';

@Component({ imports: [EnTeteCarte], template: '' })
class Hote {}

function rendre(gabarit: string): HTMLElement {
  TestBed.overrideTemplate(Hote, gabarit);
  const fixture = TestBed.createComponent(Hote);
  fixture.detectChanges();
  return fixture.nativeElement;
}

describe('EnTeteCarte', () => {
  it('rend un titre h2 qui nomme la section (aria-labelledby)', () => {
    const e = rendre(`<section aria-labelledby="titre-filieres">
      <app-en-tete-carte titre="Filières" idTitre="titre-filieres" sousTitre="3 actives" />
    </section>`);
    const titre = e.querySelector('h2')!;
    expect(titre.id).toBe('titre-filieres');
    expect(titre.textContent?.trim()).toBe('Filières');
    expect(e.querySelector('p.sous-titre')?.textContent).toBe('3 actives');
    expect(e.querySelector('h3')).toBeNull();
  });

  it('rend un h3 au niveau 3, avec le code de filière et le compteur', () => {
    const e = rendre(
      '<app-en-tete-carte titre="Génie logiciel" [niveau]="3" code="GL" [compteur]="4" />',
    );
    const titre = e.querySelector('h3')!;
    expect(titre.querySelector('.code')?.textContent).toBe('GL');
    expect(titre.querySelector('.compteur')?.textContent).toBe('4');
    expect(titre.textContent?.replace(/\s+/g, ' ').trim()).toBe('GL Génie logiciel 4');
    expect(e.querySelector('h2')).toBeNull();
  });

  it('affiche un compteur à zéro', () => {
    const e = rendre('<app-en-tete-carte titre="À relire" [compteur]="0" />');
    expect(e.querySelector('.compteur')?.textContent).toBe('0');
  });

  it("n'affiche ni compteur, ni sous-titre, ni actions quand ils sont absents", () => {
    const e = rendre('<app-en-tete-carte titre="À relire" />');
    expect(e.querySelector('.compteur')).toBeNull();
    expect(e.querySelector('p.sous-titre')).toBeNull();
    expect(e.querySelector('.actions')?.childElementCount).toBe(0);
  });

  it("place les actions à droite, le sous-titre projeté sous le titre, l'icône en décor", () => {
    const e = rendre(`<app-en-tete-carte titre="Réunions" icone="event">
      <span sous-titre>2 étudiants – <strong>1 tâche</strong></span>
      <button type="button">Consigner</button>
    </app-en-tete-carte>`);
    expect(e.querySelector('.actions button')?.textContent).toBe('Consigner');
    expect(e.querySelector('div.sous-titre [sous-titre] strong')?.textContent).toBe('1 tâche');
    expect(e.querySelector('mat-icon')?.getAttribute('aria-hidden')).toBe('true');
  });
});
