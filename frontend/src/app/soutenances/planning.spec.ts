import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { Confirmation } from '../commun/confirmation';
import { Planning } from './planning';
import { PlanningFiliere, Plannings } from './planning.api';

registerLocaleData(localeFr);

const rtSans: PlanningFiliere = {
  filiereId: 2,
  code: 'RT',
  nom: 'Réseaux et télécommunications',
  creneaux: 40,
  projets: 2,
  planning: null,
};

const rtAvec: PlanningFiliere = {
  ...rtSans,
  planning: {
    algorithme: 'GLOUTON',
    decideur: 'Brahim Oumar',
    dateGeneration: '2026-12-23T10:00:00Z',
    dureeMs: 3,
    soutenances: [
      {
        id: 7,
        date: '2027-06-14',
        heureDebut: '08:00:00',
        heureFin: '08:45:00',
        salle: 'Salle A',
        statut: 'BROUILLON',
        projet: {
          sujet: 'Portail client',
          etudiants: ['Ali Mahamat', 'Fatimé Djibrine'],
          encadrant: 'Khalil Adoum',
          encadrantExterne: true,
        },
        jury: [
          { role: 'PRESIDENT', nom: 'Hawa Ahmat' },
          { role: 'RAPPORTEUR', nom: 'Moussa Abakar' },
          { role: 'EXAMINATEUR', nom: 'Idriss Saleh' },
        ],
      },
    ],
    nonPlacees: [
      {
        projet: {
          sujet: 'Supervision réseau',
          etudiants: ['Nour Youssouf'],
          encadrant: 'Hawa Ahmat',
          encadrantExterne: false,
        },
        motif: "L'encadrant Hawa Ahmat n'a indiqué aucune disponibilité sur les créneaux de la période.",
      },
    ],
  },
};

const glSansCreneau: PlanningFiliere = {
  filiereId: 1,
  code: 'GL',
  nom: 'Génie logiciel',
  creneaux: 0,
  projets: 3,
  planning: null,
};

const vue = (...filieres: PlanningFiliere[]): Plannings => ({
  annee: '2026-2027',
  sallesActives: 4,
  filieres,
});

describe('Planning', () => {
  let http: HttpTestingController;

  async function creer(v: Plannings) {
    TestBed.configureTestingModule({
      imports: [Planning],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Planning);
    fixture.detectChanges();
    http.expectOne('/api/plannings').flush(v);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  const bouton = (el: HTMLElement, label: string) =>
    el.querySelector<HTMLButtonElement>(`button[aria-label="${label}"]`)!;

  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  it('dit en toutes lettres ce qui manque et désactive le bouton', async () => {
    const { el } = await creer(vue(glSansCreneau));
    expect(el.textContent).toContain("Définissez d'abord la période des soutenances");
    expect(el.querySelector('a[href="/soutenances/periodes"]')).not.toBeNull();
    expect(bouton(el, 'Générer le planning de GL').disabled).toBe(true);
  });

  it('signale une filière sans projet et l’absence de salle active', async () => {
    const { el } = await creer({ ...vue({ ...rtSans, projets: 0 }), sallesActives: 0 });
    expect(el.textContent).toContain("n'a aucun projet à soutenir cette année");
    expect(bouton(el, 'Générer le planning de RT').disabled).toBe(true);

    TestBed.resetTestingModule();
    const autre = await creer({ ...vue(rtSans), sallesActives: 0 });
    expect(autre.el.textContent).toContain("Aucune salle n'est active");
  });

  it('génère le planning et affiche jury, salle et soutenances non placées', async () => {
    const { fixture, el } = await creer(vue(rtSans));
    expect(el.textContent).toContain('Aucun planning généré');
    bouton(el, 'Générer le planning de RT').click();

    const req = http.expectOne({ method: 'POST', url: '/api/plannings/generer' });
    expect(req.request.body).toEqual({ filiereId: 2, algorithme: 'GLOUTON', remplacer: false });
    req.flush(rtAvec);
    await fixture.whenStable();
    fixture.detectChanges();

    const ligne = el.querySelector('tbody tr')!.textContent!;
    expect(ligne).toContain('08:00 – 08:45');
    expect(ligne).toContain('Salle A');
    expect(ligne).toContain('(externe, invité à la convocation)');
    expect(ligne).toContain('Président Hawa Ahmat');
    expect(ligne).toContain('Examinateur Idriss Saleh');
    // Le non-placement est dit par du texte et une icône, pas seulement par la couleur.
    const non = el.querySelector('.non-placees')!.textContent!;
    expect(non).toContain('1 soutenance non placée');
    expect(non).toContain("n'a indiqué aucune disponibilité");
    expect(el.textContent).toContain('1 soutenance placée sur 2');
  });

  it('demande confirmation avant de remplacer un planning brouillon', async () => {
    const { el } = await creer(vue(rtAvec));
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(true));
    bouton(el, 'Générer à nouveau le planning de RT').click();

    expect(confirmation.mock.calls[0][0].message).toBe(
      'Le planning brouillon actuel de RT (1 soutenance placée) sera remplacé par un nouveau ' +
        'calcul. Continuer ?',
    );
    const req = http.expectOne('/api/plannings/generer');
    expect(req.request.body.remplacer).toBe(true);
    req.flush(rtAvec);
  });

  it("n'envoie rien si le responsable renonce et garde le planning affiché", async () => {
    const { fixture, el } = await creer(vue(rtAvec));
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
    bouton(el, 'Générer à nouveau le planning de RT').click();
    fixture.detectChanges();

    http.expectNone('/api/plannings/generer');
    expect(confirmation).toHaveBeenCalledTimes(1);
    // Le brouillon reste affiché et le bouton n'est pas bloqué en « Calcul en cours… ».
    expect(el.querySelectorAll('tbody tr')).toHaveLength(1);
    const regenerer = bouton(el, 'Générer à nouveau le planning de RT');
    expect(regenerer.disabled).toBe(false);
    expect(regenerer.textContent).toContain('Générer à nouveau');
  });

  it('affiche le refus du serveur dans la carte de la filière', async () => {
    const { fixture, el } = await creer(vue(rtSans));
    bouton(el, 'Générer le planning de RT').click();
    http
      .expectOne('/api/plannings/generer')
      .flush(
        { detail: 'La filière RT a déjà un planning brouillon : confirmez pour le remplacer.' },
        { status: 409, statusText: 'Conflict' },
      );
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('section.bloc [role=alert]')!.textContent).toContain(
      'déjà un planning brouillon',
    );
  });

  it('affiche une erreur de chargement', async () => {
    TestBed.configureTestingModule({
      imports: [Planning],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Planning);
    fixture.detectChanges();
    http
      .expectOne('/api/plannings')
      .flush({ detail: 'Aucune année universitaire n\u2019est active.' }, { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('[role=alert]')!.textContent).toContain(
      'Aucune année universitaire',
    );
  });
});
