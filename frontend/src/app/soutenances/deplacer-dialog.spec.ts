import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { DeplacerDialog, DonneesDeplacerDialog } from './deplacer-dialog';
import { Places } from './planning.api';

registerLocaleData(localeFr);

const data: DonneesDeplacerDialog = {
  planningId: 50,
  code: 'RT',
  soutenance: {
    id: 7,
    date: '2027-06-14',
    heureDebut: '08:00:00',
    heureFin: '08:45:00',
    salle: 'Salle A',
    statut: 'BROUILLON',
    projet: {
      sujet: 'Portail client',
      etudiants: [],
      encadrant: 'Hawa Ahmat',
      encadrantExterne: false,
    },
    jury: [],
    creneauId: 101,
    salleId: 11,
    deplacee: false,
    juryModifie: false,
    placeeALaMain: false,
  },
};

const places: Places = {
  version: 3,
  soutenanceId: 7,
  creneaux: [
    {
      creneauId: 101,
      date: '2027-06-14',
      heureDebut: '08:00:00',
      heureFin: '08:45:00',
      salles: [
        { salleId: 11, nom: 'Salle A', possible: true, actuelle: true, raison: null },
        {
          salleId: 12,
          nom: 'Salle B',
          possible: false,
          actuelle: false,
          raison: 'Salle prise par une autre filière à cette heure.',
        },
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
          raison: "Moussa Abakar (président) n'est pas disponible à cette heure.",
        },
        { salleId: 12, nom: 'Salle B', possible: true, actuelle: false, raison: null },
      ],
    },
  ],
};

describe('DeplacerDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  async function creer() {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [DeplacerDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: MAT_DIALOG_DATA, useValue: data },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(DeplacerDialog);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  async function rafraichir(fixture: { whenStable(): Promise<unknown>; detectChanges(): void }) {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  afterEach(() => http.verify());

  it('montre les places possibles, puis sur demande les refusées avec leur raison', async () => {
    const { fixture, el } = await creer();
    http.expectOne('/api/plannings/50/soutenances/7/places').flush(places);
    await rafraichir(fixture);

    expect(el.textContent).toContain('Portail client');
    expect(el.querySelector('[role=status]')!.textContent).toContain('1 autre place possible.');
    expect(el.querySelectorAll('mat-radio-button')).toHaveLength(2);
    expect(el.textContent).toContain('(place actuelle)');
    expect(el.querySelector('.raison')).toBeNull();

    el.querySelector<HTMLInputElement>('mat-checkbox input')!.click();
    await rafraichir(fixture);
    expect(el.querySelectorAll('mat-radio-button')).toHaveLength(4);
    const raisons = [...el.querySelectorAll('.raison span')].map((r) =>
      r.textContent!.replace(/\s+/g, ' ').trim(),
    );
    expect(raisons).toEqual([
      'Refusée : Salle prise par une autre filière à cette heure.',
      "Refusée : Moussa Abakar (président) n'est pas disponible à cette heure.",
    ]);
  });

  it('rend la place choisie, et rien tant qu’aucune n’est choisie', async () => {
    const { fixture, el } = await creer();
    http.expectOne('/api/plannings/50/soutenances/7/places').flush(places);
    await rafraichir(fixture);
    const valider = el.querySelector<HTMLButtonElement>('button[type=submit]')!;
    expect(valider.disabled).toBe(true);
    fixture.componentInstance['valider']();
    expect(fermer).not.toHaveBeenCalled();

    // Seules les places possibles sont listées : la place actuelle (désactivée), puis 8 h 45 en salle B.
    el.querySelectorAll<HTMLInputElement>('mat-radio-button input')[1].click();
    await rafraichir(fixture);
    expect(valider.disabled).toBe(false);
    valider.click();
    expect(fermer).toHaveBeenCalledWith({ creneauId: 102, salleId: 12 });
  });

  it('dit quand aucune autre place ne convient', async () => {
    const { fixture, el } = await creer();
    http.expectOne('/api/plannings/50/soutenances/7/places').flush({
      ...places,
      creneaux: [places.creneaux[0]],
    });
    await rafraichir(fixture);
    expect(el.querySelector('[role=status]')!.textContent).toContain(
      'Aucune autre place possible pour ce jury.',
    );
  });

  it('affiche l’erreur du serveur', async () => {
    const { fixture, el } = await creer();
    http
      .expectOne('/api/plannings/50/soutenances/7/places')
      .flush(
        { detail: 'Cette soutenance n’est plus dans le planning : la page va se recharger.' },
        { status: 409, statusText: 'Conflict' },
      );
    await rafraichir(fixture);
    expect(el.querySelector('[role=alert]')!.textContent).toContain('n’est plus dans le planning');
  });
});
