import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { DonneesPlacerDialog, PlacerDialog } from './placer-dialog';
import { PlacesProjet, PropositionJury } from './planning.api';

registerLocaleData(localeFr);

const data: DonneesPlacerDialog = {
  planningId: 50,
  code: 'RT',
  nonPlacee: {
    projet: {
      sujet: 'Supervision réseau',
      etudiants: ['Nour Youssouf'],
      encadrant: 'Hawa Ahmat',
      encadrantExterne: false,
    },
    motif: 'Constat.',
    cause: 'ENCADRANT_INDISPONIBLE',
    blocagePrincipal: 'ENCADRANT_INDISPONIBLE',
    repartition: [],
    vousEtesEncadrant: false,
    projetId: 7,
    abandonne: false,
  },
};

const places: PlacesProjet = {
  version: 3,
  projetId: 7,
  creneaux: [
    {
      creneauId: 101,
      date: '2027-06-14',
      heureDebut: '08:00:00',
      heureFin: '08:45:00',
      salles: [
        {
          salleId: 11,
          nom: 'Salle A',
          possible: false,
          actuelle: false,
          raison: 'Salle prise par une autre filière à cette heure.',
        },
        { salleId: 12, nom: 'Salle B', possible: true, actuelle: false, raison: null },
      ],
    },
    {
      creneauId: 102,
      date: '2027-06-14',
      heureDebut: '08:45:00',
      heureFin: '09:30:00',
      salles: [
        {
          salleId: 11,
          nom: 'Salle A',
          possible: false,
          actuelle: false,
          raison: "Hawa Ahmat (encadrant) n'est pas disponible à cette heure.",
        },
      ],
    },
    {
      creneauId: 103,
      date: '2027-06-14',
      heureDebut: '09:30:00',
      heureFin: '10:15:00',
      salles: [{ salleId: 11, nom: 'Salle A', possible: true, actuelle: false, raison: null }],
    },
  ],
};

function proposition(creneauId: number, salleId: number): PropositionJury {
  return {
    version: 3,
    projetId: 7,
    creneauId,
    salleId,
    membres: [
      { role: 'ENCADRANT', utilisateurId: 9, nom: 'Hawa Ahmat', dOffice: true },
      { role: 'PRESIDENT', utilisateurId: 1, nom: 'Kaltouma Djibrine', dOffice: false },
      { role: 'RAPPORTEUR', utilisateurId: 2, nom: 'Yaya Djibrine', dOffice: false },
    ],
    jures: [
      {
        utilisateurId: 1,
        nom: 'Kaltouma Djibrine',
        jurys: 0,
        actuel: false,
        possible: true,
        echange: null,
        raison: null,
      },
      {
        utilisateurId: 2,
        nom: 'Yaya Djibrine',
        jurys: 0,
        actuel: false,
        possible: true,
        echange: null,
        raison: null,
      },
      {
        utilisateurId: 3,
        nom: 'Achta Adoum',
        jurys: 1,
        actuel: false,
        possible: true,
        echange: null,
        raison: null,
      },
      {
        utilisateurId: 4,
        nom: 'Fatime Oumar',
        jurys: 0,
        actuel: false,
        possible: false,
        echange: null,
        raison: "Fatime Oumar n'est pas disponible à cette heure.",
      },
    ],
  };
}

describe('PlacerDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  function creer() {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [PlacerDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: MAT_DIALOG_DATA, useValue: data },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(PlacerDialog);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  async function rafraichir(fixture: { whenStable(): Promise<unknown>; detectChanges(): void }) {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  const texte = (e: Element) => e.textContent!.replace(/\s+/g, ' ').trim();

  /** Coche la place donnée (créneau-salle), puis répond avec le jury proposé. */
  async function choisirPlace(
    fixture: Parameters<typeof rafraichir>[0],
    el: HTMLElement,
    creneauId: number,
    salleId: number,
  ) {
    const radio = [...el.querySelectorAll('.places mat-radio-button')].find(
      (r) => r.querySelector('input')!.value === `${creneauId}-${salleId}`,
    );
    radio!.querySelector('input')!.click();
    await rafraichir(fixture);
    http
      .expectOne(`/api/plannings/50/non-placees/7/jury?creneauId=${creneauId}&salleId=${salleId}`)
      .flush(proposition(creneauId, salleId));
    await rafraichir(fixture);
  }

  afterEach(() => http.verify());

  it('montre les places possibles, puis sur demande les refusées avec leur raison', async () => {
    const { fixture, el } = creer();
    http.expectOne('/api/plannings/50/non-placees/7/places').flush(places);
    await rafraichir(fixture);

    expect(texte(el.querySelector('h2')!)).toBe('Placer une soutenance – RT');
    expect(texte(el.querySelector('[role=status]')!)).toBe('event_available 2 places possibles.');
    expect([...el.querySelectorAll('.places legend')].map(texte)).toEqual([
      'lundi 14 juin, 08:00 – 08:45',
      'lundi 14 juin, 09:30 – 10:15',
    ]);
    expect(el.querySelector('.raison')).toBeNull();
    expect(el.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(true);

    el.querySelector<HTMLInputElement>('mat-checkbox input')!.click();
    await rafraichir(fixture);
    expect([...el.querySelectorAll('.places .raison span')].map(texte)).toEqual([
      'Refusée : Salle prise par une autre filière à cette heure.',
      "Refusée : Hawa Ahmat (encadrant) n'est pas disponible à cette heure.",
    ]);
  });

  it('propose le jury de la place choisie et rend la demande complète', async () => {
    const { fixture, el } = creer();
    http.expectOne({ method: 'GET' }).flush(places);
    await rafraichir(fixture);
    await choisirPlace(fixture, el, 103, 11);

    expect(
      [...el.querySelectorAll('.jury > li')].map((li) =>
        texte(li).replace(/ ?manage_accounts Changer$/, ''),
      ),
    ).toEqual([
      "Encadrant Hawa Ahmat (siège d'office)",
      'Président Kaltouma Djibrine',
      'Rapporteur Yaya Djibrine',
    ]);
    expect(texte(el.querySelector('.annonce')!)).toBe(
      'Jury proposé : président Kaltouma Djibrine, rapporteur Yaya Djibrine.',
    );
    const valider = el.querySelector<HTMLButtonElement>('button[type=submit]')!;
    expect(valider.disabled).toBe(false);
    valider.click();
    expect(fermer).toHaveBeenCalledWith({
      creneauId: 103,
      salleId: 11,
      jury: { PRESIDENT: 1, RAPPORTEUR: 2 },
    });
  });

  it('échange deux rôles quand on choisit une personne déjà proposée', async () => {
    const { fixture, el } = creer();
    http.expectOne({ method: 'GET' }).flush(places);
    await rafraichir(fixture);
    await choisirPlace(fixture, el, 103, 11);

    const changer = el.querySelector<HTMLButtonElement>('button[data-role=PRESIDENT]')!;
    expect(changer.getAttribute('aria-expanded')).toBe('false');
    changer.click();
    await rafraichir(fixture);
    expect(changer.getAttribute('aria-expanded')).toBe('true');
    const lignes = [...el.querySelectorAll('.liste-jures mat-radio-button')].map(texte);
    expect(lignes).toEqual([
      'Kaltouma Djibrine · aucun jury dans ce planning',
      "Yaya Djibrine · aucun jury dans ce planning · rapporteur proposé : les deux rôles s'échangeront",
      'Achta Adoum · 1 jury dans ce planning',
    ]);

    el.querySelectorAll<HTMLInputElement>('.liste-jures mat-radio-button input')[1].click();
    await rafraichir(fixture);
    expect(texte(el.querySelector('.annonce')!)).toBe(
      'Yaya Djibrine devient président et Kaltouma Djibrine rapporteur.',
    );
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    expect(fermer).toHaveBeenCalledWith({
      creneauId: 103,
      salleId: 11,
      jury: { PRESIDENT: 2, RAPPORTEUR: 1 },
    });
  });

  it('remplace un juré, et montre sur demande les jurés refusés avec leur raison', async () => {
    const { fixture, el } = creer();
    http.expectOne({ method: 'GET' }).flush(places);
    await rafraichir(fixture);
    await choisirPlace(fixture, el, 103, 11);

    el.querySelector<HTMLButtonElement>('button[data-role=RAPPORTEUR]')!.click();
    await rafraichir(fixture);
    el.querySelectorAll<HTMLInputElement>('.liste-jures mat-radio-button input')[2].click();
    await rafraichir(fixture);
    expect(texte(el.querySelector('.annonce')!)).toBe(
      'Achta Adoum remplace Yaya Djibrine comme rapporteur.',
    );
    el.querySelector<HTMLInputElement>('.liste-jures mat-checkbox input')!.click();
    await rafraichir(fixture);
    expect([...el.querySelectorAll('.refuses li span')].map(texte)).toEqual([
      "Fatime Oumar : Fatime Oumar n'est pas disponible à cette heure.",
    ]);
  });

  it('dit qu’une nouvelle place remplace les choix de jury faits à la main', async () => {
    const { fixture, el } = creer();
    http.expectOne({ method: 'GET' }).flush(places);
    await rafraichir(fixture);
    await choisirPlace(fixture, el, 103, 11);
    el.querySelector<HTMLButtonElement>('button[data-role=RAPPORTEUR]')!.click();
    await rafraichir(fixture);
    el.querySelectorAll<HTMLInputElement>('.liste-jures mat-radio-button input')[2].click();
    await rafraichir(fixture);

    await choisirPlace(fixture, el, 101, 12);
    const annonce = el.querySelector('.annonce')!;
    expect(annonce.getAttribute('role')).toBe('status');
    expect(texte(annonce)).toBe(
      'Nouvelle place : un nouveau jury est proposé et remplace vos choix de jury. président ' +
        'Kaltouma Djibrine, rapporteur Yaya Djibrine.',
    );
    expect(el.querySelector('.liste-jures')).toBeNull();
  });

  it('affiche la raison quand la place ne permet plus de jury', async () => {
    const { fixture, el } = creer();
    http.expectOne({ method: 'GET' }).flush(places);
    await rafraichir(fixture);
    el.querySelector<HTMLInputElement>('.places mat-radio-button input')!.click();
    await rafraichir(fixture);
    http
      .expectOne({ method: 'GET' })
      .flush(
        { detail: 'Salle prise par une autre filière à cette heure.' },
        { status: 409, statusText: 'Conflict' },
      );
    await rafraichir(fixture);
    expect(el.querySelector('[role=alert]')!.textContent).toContain('Salle prise');
    expect(el.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(true);
  });
});
