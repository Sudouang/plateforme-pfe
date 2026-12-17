import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { JalonsFilieres, probleme } from './jalons-filieres';
import { Jalons, JalonsFiliere } from './jalons.api';

registerLocaleData(localeFr);

/** Une date à n jours d'aujourd'hui, au format aaaa-mm-jj. */
function dans(n: number): string {
  const d = new Date();
  d.setDate(d.getDate() + n);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

const rt: JalonsFiliere = {
  filiereId: 2,
  code: 'RT',
  nom: 'Réseaux et télécommunications',
  jalons: [],
  projets: 3,
  modifiePar: null,
  modifieLe: null,
};

const jalons: Jalons = {
  annee: '2026-2027',
  debutAnnee: dans(-60),
  finAnnee: dans(200),
  proposes: ['Cahier des charges', 'Conception', 'Rapport intermédiaire', 'Rapport final'],
  filieres: [rt],
};

describe('JalonsFilieres', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  function ouvrir(j: Jalons = jalons) {
    const fixture = TestBed.createComponent(JalonsFilieres);
    fixture.detectChanges();
    http.expectOne('/api/jalons').flush(j);
    fixture.detectChanges();
    return fixture;
  }

  function enregistrer(el: HTMLElement): HTMLButtonElement {
    return el.querySelector(
      'button[aria-label="Enregistrer les jalons de RT"]',
    ) as HTMLButtonElement;
  }

  function saisir(champ: HTMLInputElement, valeur: string): void {
    champ.value = valeur;
    champ.dispatchEvent(new Event('input'));
  }

  it('propose les quatre jalons et les enregistre triés par date', () => {
    const fixture = ouvrir();
    const el = fixture.nativeElement as HTMLElement;
    const noms = [...el.querySelectorAll<HTMLInputElement>('input[type=text]')].map((c) => c.value);
    expect(noms).toEqual(jalons.proposes);
    expect(el.textContent).toContain('Jalons proposés');
    expect(el.textContent).toContain('3 projets');
    expect(el.textContent).toContain('Fixez la date du jalon « Cahier des charges »');
    expect(enregistrer(el).disabled).toBe(true);

    const dates = el.querySelectorAll<HTMLInputElement>('input[type=date]');
    expect(dates[0].max).toBe(jalons.finAnnee);
    // Saisies dans le désordre : l'envoi les trie.
    saisir(dates[0], dans(20));
    saisir(dates[1], dans(10));
    saisir(dates[2], dans(30));
    saisir(dates[3], dans(40));
    fixture.detectChanges();
    expect(enregistrer(el).disabled).toBe(false);
    enregistrer(el).click();

    const requete = http.expectOne('/api/jalons/2');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({
      jalons: [
        { id: null, nom: 'Conception', dateLimite: dans(10) },
        { id: null, nom: 'Cahier des charges', dateLimite: dans(20) },
        { id: null, nom: 'Rapport intermédiaire', dateLimite: dans(30) },
        { id: null, nom: 'Rapport final', dateLimite: dans(40) },
      ],
    });
    requete.flush({
      ...rt,
      jalons: [
        { id: 11, nom: 'Conception', dateLimite: dans(10), passe: false },
        { id: 12, nom: 'Cahier des charges', dateLimite: dans(20), passe: false },
      ],
      modifiePar: 'Brahim Oumar',
      modifieLe: '2026-01-10T08:00:00Z',
    });
    fixture.detectChanges();
    expect(el.textContent).toContain('modifiés par Brahim Oumar, le 10 janvier 2026');
    expect(el.textContent).not.toContain('Jalons proposés');
    expect(enregistrer(el).disabled).toBe(true);
  });

  it('modifie, retire et ajoute des jalons', () => {
    const fixture = ouvrir({
      ...jalons,
      filieres: [
        {
          ...rt,
          jalons: [
            { id: 5, nom: 'Cahier des charges', dateLimite: dans(-3), passe: true },
            { id: 6, nom: 'Conception', dateLimite: dans(15), passe: false },
          ],
        },
      ],
    });
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Date passée');
    expect(enregistrer(el).disabled).toBe(true);

    (
      el.querySelector(
        'button[aria-label="Retirer le jalon Conception de RT"]',
      ) as HTMLButtonElement
    ).click();
    (el.querySelector('button[aria-label="Ajouter un jalon à RT"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    const noms = el.querySelectorAll<HTMLInputElement>('input[type=text]');
    saisir(noms[1], 'cahier des charges');
    fixture.detectChanges();
    expect(el.textContent).toContain('Deux jalons portent le nom « cahier des charges »');
    saisir(noms[1], 'Rapport final');
    saisir(el.querySelectorAll<HTMLInputElement>('input[type=date]')[1], dans(50));
    fixture.detectChanges();
    expect(enregistrer(el).disabled).toBe(false);
    enregistrer(el).click();
    const requete = http.expectOne('/api/jalons/2');
    expect(requete.request.body).toEqual({
      jalons: [
        { id: 5, nom: 'Cahier des charges', dateLimite: dans(-3) },
        { id: null, nom: 'Rapport final', dateLimite: dans(50) },
      ],
    });
    requete.flush(
      { message: 'x', detail: 'Les jalons se suivent.' },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();
    expect(enregistrer(el).disabled).toBe(false);
  });

  it('annule les modifications', () => {
    const fixture = ouvrir();
    const el = fixture.nativeElement as HTMLElement;
    (
      el.querySelector(
        'button[aria-label="Retirer le jalon Conception de RT"]',
      ) as HTMLButtonElement
    ).click();
    fixture.detectChanges();
    expect(el.querySelectorAll('input[type=text]').length).toBe(3);
    const annuler = [...el.querySelectorAll('button')].find(
      (b) => b.textContent?.trim() === 'Annuler',
    );
    annuler!.click();
    fixture.detectChanges();
    expect(el.querySelectorAll('input[type=text]').length).toBe(4);
  });

  it('vérifie la liste comme le serveur', () => {
    const debut = '2026-10-01';
    const fin = '2027-07-31';
    const jour = '2026-12-17';
    const l = (id: number | null, nom: string, dateLimite: string) => ({
      cle: 0,
      id,
      nom,
      dateLimite,
    });
    expect(probleme([l(null, 'A', '2027-01-10')], [], debut, fin, jour)).toBeNull();
    expect(probleme([l(null, ' ', '2027-01-10')], [], debut, fin, jour)).toContain(
      'doit avoir un nom',
    );
    expect(probleme([l(null, 'A', '2027-08-01')], [], debut, fin, jour)).toContain(
      "dans l'année universitaire",
    );
    expect(probleme([l(null, 'A', '2026-12-01')], [], debut, fin, jour)).toContain('déjà passée');
    expect(
      probleme(
        [l(4, 'A', '2026-12-01')],
        [{ id: 4, nom: 'A', dateLimite: '2026-12-01', passe: true }],
        debut,
        fin,
        jour,
      ),
    ).toBeNull();
    expect(
      probleme([l(null, 'A', '2027-01-10'), l(null, 'B', '2027-01-10')], [], debut, fin, jour),
    ).toContain('même jour');
    const treize = Array.from({ length: 13 }, (_, i) => l(null, `J${i}`, `2027-02-${10 + i}`));
    expect(probleme(treize, [], debut, fin, jour)).toContain('au plus 12');
  });
});
