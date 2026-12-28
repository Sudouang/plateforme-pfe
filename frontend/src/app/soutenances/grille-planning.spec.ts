import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { DepotSoutenance, GrillePlanning } from './grille-planning';
import { Places, PlanningVue, SoutenanceVue } from './planning.api';

registerLocaleData(localeFr);

const soutenance: SoutenanceVue = {
  id: 7,
  date: '2027-06-14',
  heureDebut: '08:00:00',
  heureFin: '08:45:00',
  salle: 'Salle A',
  statut: 'BROUILLON',
  projet: {
    sujet: 'Portail client',
    etudiants: ['Ali Mahamat'],
    encadrant: 'Hawa Ahmat',
    encadrantExterne: false,
  },
  jury: [],
  creneauId: 101,
  salleId: 11,
  deplacee: true,
  juryModifie: false,
  placeeALaMain: false,
};

const planning: PlanningVue = {
  algorithme: 'GLOUTON',
  decideur: 'Brahim Oumar',
  dateGeneration: '2026-12-23T10:00:00Z',
  dureeMs: 3,
  qualite: null,
  aRegenerer: false,
  soutenances: [soutenance],
  nonPlacees: [],
  id: 50,
  version: 3,
  ajustements: 1,
  deplacements: 1,
  placements: 0,
  dernierAjustement: null,
  creneaux: [
    { id: 101, date: '2027-06-14', heureDebut: '08:00:00', heureFin: '08:45:00' },
    { id: 102, date: '2027-06-14', heureDebut: '08:45:00', heureFin: '09:30:00' },
    { id: 103, date: '2027-06-15', heureDebut: '08:00:00', heureFin: '08:45:00' },
  ],
  salles: [
    { id: 11, nom: 'Salle A' },
    { id: 12, nom: 'Salle B' },
  ],
  horsListe: 0,
  publication: null,
  retraits: 0,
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
          raison: 'Salle prise par une autre filière à cette heure.',
        },
        { salleId: 12, nom: 'Salle B', possible: true, actuelle: false, raison: null },
      ],
    },
  ],
};

describe('GrillePlanning', () => {
  let http: HttpTestingController;

  function creer() {
    TestBed.configureTestingModule({
      imports: [GrillePlanning],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(GrillePlanning);
    fixture.componentRef.setInput('planning', planning);
    fixture.componentRef.setInput('code', 'RT');
    fixture.detectChanges();
    const grille = fixture.componentInstance;
    const depots: DepotSoutenance[] = [];
    grille.deposer.subscribe((d) => depots.push(d));
    return { fixture, grille, depots, el: fixture.nativeElement as HTMLElement };
  }

  afterEach(() => http.verify());

  const commencer = (grille: GrillePlanning) =>
    grille['commencer']({ source: { data: soutenance } } as never);

  const deposerSur = (grille: GrillePlanning, creneauId: number, salleId: number) =>
    grille['deposerSur']({
      item: { data: soutenance },
      container: { data: { creneauId, salleId } },
    } as never);

  it('range les créneaux par jour et les salles en colonnes', () => {
    const { el } = creer();
    expect([...el.querySelectorAll('thead th')].map((th) => th.textContent!.trim())).toEqual([
      'Créneau',
      'Salle A',
      'Salle B',
    ]);
    const jours = [...el.querySelectorAll('.jour th')].map((th) => th.textContent!.trim());
    expect(jours).toEqual(['lundi 14 juin', 'mardi 15 juin']);
    const premiere = el.querySelectorAll('tbody tr')[1];
    expect(premiere.querySelector('th')!.textContent).toContain('08:00 – 08:45');
    expect(premiere.querySelectorAll('td')[0].textContent).toContain('Portail client');
    expect(premiere.querySelectorAll('td')[0].textContent).toContain('déplacée à la main');
    expect(premiere.querySelectorAll('td')[1].querySelector('.carte')).toBeNull();
  });

  it('demande au serveur l’état des cases et le montre par une icône, pas seulement la couleur', () => {
    const { fixture, grille, el } = creer();
    commencer(grille);
    grille['entrer']({ creneauId: 102, salleId: 11 });
    fixture.detectChanges();
    // Réponse pas encore arrivée : aucune case n'est marquée, le dépôt reste possible.
    expect(el.querySelector('.etat-survol')!.textContent).toContain('Vérification de cette place…');
    expect(el.querySelector('.case.refusee')).toBeNull();

    http.expectOne('/api/plannings/50/soutenances/7/places').flush(places);
    fixture.detectChanges();

    const refusee = el.querySelector('.case.refusee')!;
    expect(refusee.querySelector('mat-icon')!.textContent).toBe('block');
    expect(el.querySelectorAll('.case.possible')).toHaveLength(2);
    expect(el.querySelector('.etat-survol')!.textContent).toContain(
      'Refusée : Salle prise par une autre filière à cette heure.',
    );
    grille['entrer']({ creneauId: 101, salleId: 11 });
    fixture.detectChanges();
    expect(el.querySelector('.etat-survol')!.textContent).toContain('Place actuelle');
    grille['entrer']({ creneauId: 101, salleId: 12 });
    fixture.detectChanges();
    expect(el.querySelector('.etat-survol')!.textContent).toContain('Place possible : Salle B.');
  });

  it('émet le dépôt sur une autre case, même sur une case refusée : le serveur tranche', () => {
    const { grille, depots } = creer();
    commencer(grille);
    http.expectOne('/api/plannings/50/soutenances/7/places').flush(places);
    deposerSur(grille, 102, 11);
    expect(depots).toEqual([{ soutenance, creneauId: 102, salleId: 11 }]);
  });

  it('ne fait rien quand la soutenance est reposée sur sa place', () => {
    const { grille, depots } = creer();
    commencer(grille);
    http.expectOne('/api/plannings/50/soutenances/7/places').flush(places);
    deposerSur(grille, 101, 11);
    expect(depots).toEqual([]);
  });

  it('ignore une réponse arrivée après la fin du glissement et une erreur du serveur', () => {
    const { fixture, grille, el } = creer();
    commencer(grille);
    grille['terminer']();
    http.expectOne('/api/plannings/50/soutenances/7/places').flush(places);
    fixture.detectChanges();
    expect(el.querySelector('.case.possible')).toBeNull();
    expect(el.querySelector('.etat-survol')!.textContent).toContain('Faites glisser');

    commencer(grille);
    http
      .expectOne('/api/plannings/50/soutenances/7/places')
      .flush({ detail: 'Erreur' }, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();
    expect(el.querySelector('.case.refusee')).toBeNull();
  });
});
