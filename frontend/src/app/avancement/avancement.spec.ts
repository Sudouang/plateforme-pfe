import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Avancement, compte, libelleEtat } from './avancement';
import { Avancement as Vue, EtatJalon } from './avancement.api';

registerLocaleData(localeFr);

function etat(jalonId: number, e: Partial<EtatJalon>): EtatJalon {
  return {
    jalonId,
    etat: 'AUCUN',
    version: null,
    deposeLe: null,
    deposeEnRetard: false,
    enRetard: false,
    ...e,
  };
}

const vue: Vue = {
  annee: '2026-2027',
  filieres: [
    {
      id: 1,
      code: 'RT',
      nom: 'Réseaux et télécommunications',
      projetsEnRetard: 2,
      jalons: [
        {
          id: 10,
          nom: 'Cahier des charges',
          dateLimite: '2026-12-07',
          passe: true,
          projets: 3,
          valides: 1,
          deposes: 2,
          pourcentage: 33,
          enRetard: 2,
        },
        {
          id: 11,
          nom: 'Conception',
          dateLimite: '2027-01-15',
          passe: false,
          projets: 3,
          valides: 0,
          deposes: 1,
          pourcentage: 0,
          enRetard: 0,
        },
      ],
      projets: [
        {
          id: 1,
          titre: 'Annuaire du campus',
          etudiants: 'Moussa Youssouf',
          encadrant: 'Hawa Ahmat',
          retards: 1,
          jalons: [
            etat(10, { etat: 'A_REVOIR', version: 2, enRetard: true, deposeEnRetard: true }),
            etat(11, {}),
          ],
        },
        {
          id: 2,
          titre: 'Messagerie interne',
          etudiants: 'Khadija Mahamat',
          encadrant: 'Hawa Ahmat',
          retards: 1,
          jalons: [etat(10, { enRetard: true }), etat(11, {})],
        },
        {
          id: 3,
          titre: "Supervision d'un réseau",
          etudiants: 'Ali Haggar et Fatimé Ahmat',
          encadrant: 'Hawa Ahmat',
          retards: 0,
          jalons: [
            etat(10, { etat: 'VALIDE', version: 1 }),
            etat(11, { etat: 'EN_ATTENTE', version: 1 }),
          ],
        },
      ],
    },
    {
      id: 2,
      code: 'GL',
      nom: 'Génie logiciel',
      projetsEnRetard: 0,
      jalons: [],
      projets: [],
    },
  ],
};

describe('Avancement', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Avancement>;

  function ouvrir(): HTMLElement {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Avancement);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }
  afterEach(() => http.verify());

  function charger(v: Vue = vue): HTMLElement {
    const el = ouvrir();
    http.expectOne('/api/avancement').flush(v);
    fixture.detectChanges();
    return el;
  }

  it('montre le pourcentage de chaque jalon', () => {
    const el = charger();
    expect(el.textContent).toContain('Année 2026-2027.');
    const rt = el.querySelector('section[aria-labelledby="titre-RT"]')!;
    expect(rt.querySelector('app-etiquette[data-etat="danger"]')?.textContent).toContain(
      '2 projets en retard sur 3',
    );
    const jalons = rt.querySelectorAll('ul.jalons > li');
    expect(jalons.length).toBe(2);
    expect(jalons[0].classList).toContain('passe');
    expect(jalons[0].querySelector('.pourcentage')?.textContent).toBe('33 %');
    // US-68 : la barre de la charte, nommée pour les lecteurs d'écran.
    const barre = jalons[0].querySelector('app-barre-progression [role="progressbar"]')!;
    expect(barre.getAttribute('aria-valuenow')).toBe('33');
    expect(barre.getAttribute('aria-label')).toBe('Livrables validés pour Cahier des charges');
    expect((jalons[0].querySelector('.rempli') as HTMLElement).style.width).toBe('33%');
    expect(jalons[0].querySelector('.details')?.textContent).toContain('1 validé sur 3');
    expect(jalons[0].querySelector('.details')?.textContent).toContain('2 déposés');
    const retard = jalons[0].querySelector('app-etiquette.en-retard')!;
    expect(retard.getAttribute('data-etat')).toBe('danger');
    expect(retard.textContent).toContain('2 projets en retard');
    expect(jalons[1].querySelector('.en-retard')).toBeNull();
    expect(jalons[1].querySelector('.details')?.textContent).toContain('0 validé sur 3');
  });

  it('signale les projets et les jalons en retard par une étiquette', () => {
    const el = charger();
    const lignes = el.querySelectorAll('section[aria-labelledby="titre-RT"] tbody tr');
    expect(lignes.length).toBe(3);
    expect(lignes[0].classList).toContain('ligne-retard');
    const nb = lignes[0].querySelector('app-etiquette.nb-retards')!;
    expect(nb.getAttribute('data-etat')).toBe('danger');
    expect(nb.textContent).toContain('1 jalon en retard');
    const cases = lignes[0].querySelectorAll('td');
    expect(cases[0].classList).toContain('retard');
    // Le retard se lit en texte, avec une icône, pas seulement en couleur (BNF-07).
    expect(cases[0].querySelector('app-etiquette.mention mat-icon')?.textContent).toBe('error');
    expect(cases[0].textContent).toContain('En retard');
    expect(cases[0].textContent).toContain('À revoir (v2)');
    expect(cases[0].textContent).toContain('déposé en retard');
    expect(cases[1].classList).not.toContain('retard');
    expect(cases[1].textContent?.trim()).toBe('À venir');
    expect(lignes[1].querySelector('td')?.textContent).toContain('Rien déposé');
    expect(lignes[2].classList).not.toContain('ligne-retard');
    expect(lignes[2].querySelector('td.valide')?.textContent).toContain('Validé (v1)');
    expect(lignes[2].textContent).toContain('Ali Haggar et Fatimé Ahmat · encadré par Hawa Ahmat');
  });

  it('filtre les projets en retard', () => {
    const el = charger();
    (el.querySelector('mat-checkbox input') as HTMLInputElement).click();
    fixture.detectChanges();
    const titres = Array.from(
      el.querySelectorAll('section[aria-labelledby="titre-RT"] tbody .titre'),
    );
    expect(titres.map((t) => t.textContent)).toEqual(['Annuaire du campus', 'Messagerie interne']);
  });

  it('dit quand le calendrier ou les projets manquent', () => {
    const el = charger();
    const gl = el.querySelector('section[aria-labelledby="titre-GL"]')!;
    expect(gl.textContent).toContain("Le calendrier des jalons n'est pas encore fixé.");
    expect(gl.querySelector('a')?.getAttribute('href')).toBe('/jalons/filieres');
    expect(gl.querySelector('app-etiquette')).toBeNull();

    const sansProjet: Vue = {
      annee: '2026-2027',
      filieres: [{ ...vue.filieres[0], projets: [], projetsEnRetard: 0 }],
    };
    sansProjet.filieres[0].jalons = [
      { ...vue.filieres[0].jalons[0], pourcentage: null, projets: 0 },
    ];
    fixture.destroy();
    TestBed.resetTestingModule();
    const el2 = charger(sansProjet);
    expect(el2.textContent).toContain("Aucun projet n'est encore affecté dans cette filière.");
    expect(el2.querySelector('.sans-projet')?.textContent).toBe('Aucun projet');
    expect(el2.querySelector('table')).toBeNull();
  });

  it('affiche l’erreur et permet de réessayer', () => {
    const el = ouvrir();
    http
      .expectOne('/api/avancement')
      .flush(
        { detail: "Vous n'êtes responsable d'aucune filière active." },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    expect(el.querySelector('[role="alert"]')?.textContent).toContain(
      "Vous n'êtes responsable d'aucune filière active.",
    );
    (el.querySelector('[role="alert"] button') as HTMLButtonElement).click();
    http.expectOne('/api/avancement').flush({ annee: '2026-2027', filieres: [] });
    fixture.detectChanges();
    expect(el.querySelector('[role="alert"]')).toBeNull();
    expect(el.textContent).toContain('Aucune filière active.');
  });

  it('nomme les états et accorde les comptes', () => {
    expect(libelleEtat(etat(1, { etat: 'EN_ATTENTE', version: 3 }))).toBe(
      'En attente de relecture (v3)',
    );
    expect(compte(1, 'projet')).toBe('1 projet');
    expect(compte(2, 'jalon')).toBe('2 jalons');
  });
});
