import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ColonneTriable, Tri, trierListe } from './colonne-triable';

@Component({
  imports: [ColonneTriable],
  template: `
    <table>
      <thead>
        <tr>
          <th appColonneTriable="nom" [tri]="tri()" (triChange)="tri.set($event)">Nom</th>
          <th appColonneTriable="code" [tri]="tri()" (triChange)="tri.set($event)">Code</th>
        </tr>
      </thead>
    </table>
  `,
})
class Hote {
  readonly tri = signal<Tri>({ colonne: 'nom', sens: 'asc' });
}

describe('ColonneTriable', () => {
  it('annonce le tri par aria-sort et l’inverse au second clic', async () => {
    const fixture = TestBed.createComponent(Hote);
    await fixture.whenStable();
    const [nom, code] = Array.from(
      fixture.nativeElement.querySelectorAll('th') as NodeListOf<HTMLElement>,
    );
    expect(nom.getAttribute('scope')).toBe('col');
    expect(nom.getAttribute('aria-sort')).toBe('ascending');
    expect(nom.querySelector('mat-icon')?.textContent).toContain('arrow_upward');
    expect(code.hasAttribute('aria-sort')).toBe(false);
    expect(code.querySelector('mat-icon')).toBeNull();
    // Le bouton porte le seul texte de l'en-tête : son nom lu est « Nom ».
    expect(nom.querySelector('button')?.textContent?.trim()).toMatch(/^Nom/);

    nom.querySelector('button')!.click();
    await fixture.whenStable();
    expect(fixture.componentInstance.tri()).toEqual({ colonne: 'nom', sens: 'desc' });
    expect(nom.getAttribute('aria-sort')).toBe('descending');

    code.querySelector('button')!.click();
    await fixture.whenStable();
    expect(fixture.componentInstance.tri()).toEqual({ colonne: 'code', sens: 'asc' });
    expect(nom.hasAttribute('aria-sort')).toBe(false);
    expect(code.getAttribute('aria-sort')).toBe('ascending');
  });
});

describe('trierListe', () => {
  const liste = [
    { id: 3, nom: 'école', n: 2, actif: true },
    { id: 1, nom: 'Zinder', n: 10, actif: false },
    { id: 2, nom: 'Abéché', n: 2, actif: true },
    { id: 4, nom: 'Ecole', n: 1, actif: true },
  ];
  const valeurs = { nom: (x: (typeof liste)[0]) => x.nom, n: (x: (typeof liste)[0]) => x.n };

  it('trie les textes selon l’ordre français, sans casse ni accents, puis par identifiant', () => {
    expect(trierListe(liste, { colonne: 'nom', sens: 'asc' }, valeurs).map((x) => x.id)).toEqual([
      2, 3, 4, 1,
    ]);
    // En sens inverse, l'identifiant départage toujours dans l'ordre croissant.
    expect(trierListe(liste, { colonne: 'nom', sens: 'desc' }, valeurs).map((x) => x.id)).toEqual([
      1, 3, 4, 2,
    ]);
  });

  it('trie les nombres comme des nombres et ne modifie pas la liste reçue', () => {
    expect(trierListe(liste, { colonne: 'n', sens: 'asc' }, valeurs).map((x) => x.id)).toEqual([
      4, 2, 3, 1,
    ]);
    expect(liste.map((x) => x.id)).toEqual([3, 1, 2, 4]);
  });
});
