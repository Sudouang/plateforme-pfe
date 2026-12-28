import { LiveAnnouncer } from '@angular/cdk/a11y';
import { BreakpointObserver } from '@angular/cdk/layout';
import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { By } from '@angular/platform-browser';
import { of } from 'rxjs';
import { Confirmation } from '../commun/confirmation';
import { Session } from '../core/auth/auth.service';
import { GrillePlanning } from './grille-planning';
import { JuresFiliere } from './jures.api';
import { ResultatPublierDialog } from './publier-dialog';
import { ResultatRetirerDialog } from './retirer-dialog';
import {
  ecartPenalites,
  LARGEUR_ETROITE,
  Planning,
  resumeAjustements,
  signalRegenerer,
} from './planning';
import {
  ChoixJure,
  DemandePlacement,
  NonPlaceeVue,
  PlanningFiliere,
  Plannings,
  PlanningVue,
} from './planning.api';

registerLocaleData(localeFr);

const rtSans: PlanningFiliere = {
  filiereId: 2,
  code: 'RT',
  nom: 'Réseaux et télécommunications',
  creneaux: 40,
  projets: 2,
  juresAutorises: 5,
  planning: null,
};

const rtAvec: PlanningFiliere = {
  ...rtSans,
  planning: {
    algorithme: 'GLOUTON',
    decideur: 'Brahim Oumar',
    dateGeneration: '2026-12-23T10:00:00Z',
    dureeMs: 3,
    qualite: null,
    aRegenerer: false,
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
          { role: 'PRESIDENT', nom: 'Hawa Ahmat', horsListe: false },
          { role: 'RAPPORTEUR', nom: 'Moussa Abakar', horsListe: false },
          { role: 'EXAMINATEUR', nom: 'Idriss Saleh', horsListe: false },
        ],
        creneauId: 101,
        salleId: 11,
        deplacee: false,
        juryModifie: false,
        placeeALaMain: false,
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
        motif:
          'Aucun créneau de la période ne convient avec les données de la génération. Hawa Ahmat, ' +
          "l'encadrant, n'a déclaré aucune disponibilité couvrant un créneau de la période. " +
          'Sur 40 créneaux : encadrant indisponible sur 40.',
        cause: 'ENCADRANT_INDISPONIBLE',
        blocagePrincipal: 'ENCADRANT_INDISPONIBLE',
        repartition: [{ blocage: 'ENCADRANT_INDISPONIBLE', creneaux: 40 }],
        vousEtesEncadrant: false,
        projetId: 7,
        abandonne: false,
      },
    ],
    id: 50,
    version: 3,
    ajustements: 0,
    deplacements: 0,
    placements: 0,
    dernierAjustement: null,
    creneaux: [
      { id: 101, date: '2027-06-14', heureDebut: '08:00:00', heureFin: '08:45:00' },
      { id: 102, date: '2027-06-14', heureDebut: '08:45:00', heureFin: '09:30:00' },
    ],
    salles: [
      { id: 11, nom: 'Salle A' },
      { id: 12, nom: 'Salle B' },
    ],
    horsListe: 0,
    publication: null,
    retraits: 0,
  },
};

const glSansCreneau: PlanningFiliere = {
  filiereId: 1,
  code: 'GL',
  nom: 'Génie logiciel',
  creneaux: 0,
  projets: 3,
  juresAutorises: null,
  planning: null,
};

const vue = (...filieres: PlanningFiliere[]): Plannings => ({
  annee: '2026-2027',
  sallesActives: 4,
  filieres,
  calculEnCours: false,
  filiereEnCalcul: null,
});

describe('Planning', () => {
  let http: HttpTestingController;

  /**
   * Sans attendre la stabilité : utilisable avec de faux minuteurs. large : écran d'au moins 960 px,
   * où la grille de glisser-déposer s'affiche (US-44). etroit : écran de moins de 600 px, où les
   * soutenances s'affichent en cartes (US-76).
   */
  function creerTout(v: Plannings, large = false, etroit = false) {
    TestBed.configureTestingModule({
      imports: [Planning],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: LOCALE_ID, useValue: 'fr' },
        {
          provide: BreakpointObserver,
          useValue: {
            observe: (requete: string) =>
              of({ matches: requete === LARGEUR_ETROITE ? etroit : large, breakpoints: {} }),
          },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Planning);
    fixture.detectChanges();
    http.expectOne('/api/plannings').flush(v);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  async function creer(v: Plannings, large = false, etroit = false) {
    const cree = creerTout(v, large, etroit);
    await cree.fixture.whenStable();
    cree.fixture.detectChanges();
    return cree;
  }

  const bouton = (el: HTMLElement, label: string) =>
    el.querySelector<HTMLButtonElement>(`button[aria-label="${label}"]`)!;

  afterEach(() => {
    sessionStorage.clear();
    http.verify();
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  const choisirGlouton = (el: HTMLElement) =>
    el.querySelector<HTMLInputElement>('mat-radio-button[value="GLOUTON"] input')!.click();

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
    expect(req.request.body).toEqual({ filiereId: 2, algorithme: 'TIMEFOLD', remplacer: false });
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
    expect(non).toContain("n'a déclaré aucune disponibilité");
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

  it('envoie l’algorithme glouton quand il est choisi', async () => {
    const { fixture, el } = await creer(vue(rtSans));
    const annonce = vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce').mockResolvedValue();
    choisirGlouton(el);
    fixture.detectChanges();
    bouton(el, 'Générer le planning de RT').click();
    fixture.detectChanges();

    expect(annonce).toHaveBeenCalledWith(
      "Calcul du planning de RT lancé avec l'algorithme glouton.",
    );
    expect(el.textContent).toContain("Calcul avec l'algorithme glouton");
    const req = http.expectOne('/api/plannings/generer');
    expect(req.request.body.algorithme).toBe('GLOUTON');
    req.flush(rtAvec);
  });

  it('montre l’avancement de Timefold et l’annonce au début seulement', async () => {
    const { fixture, el } = await creer(vue(rtSans));
    vi.useFakeTimers();
    const annonce = vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce').mockResolvedValue();
    bouton(el, 'Générer le planning de RT').click();
    fixture.detectChanges();

    expect(annonce).toHaveBeenCalledWith(
      'Calcul du planning de RT lancé avec Timefold : 25 secondes au plus.',
    );
    expect(el.querySelector('mat-progress-bar')!.getAttribute('aria-label')).toBe(
      'Avancement du calcul de RT',
    );
    expect(el.querySelector('mat-radio-group input')!.hasAttribute('disabled')).toBe(true);
    vi.advanceTimersByTime(10_000);
    fixture.detectChanges();
    expect(el.querySelector('.calcul')!.textContent).toContain('10 s écoulées sur 25 s au plus');
    expect(annonce).toHaveBeenCalledTimes(1);

    http.expectOne('/api/plannings/generer').flush({
      ...rtAvec,
      planning: {
        ...rtAvec.planning!,
        algorithme: 'TIMEFOLD',
        dureeMs: 12_400,
        qualite: { equilibre: 21, trous: 1, specialite: 1, salles: 0, total: 27 },
      },
    });
    fixture.detectChanges();
    expect(el.querySelector('.calcul')).toBeNull();
    expect(el.textContent).toContain('algorithme Timefold, généré en 12,4 s');
    const qualite = el.querySelector('.qualite')!.textContent!.replace(/\s+/g, ' ');
    expect(qualite).toContain('total 27');
    expect(qualite).toContain('membres hors de la spécialité du sujet 1');
  });

  it('attend la fin d’un autre calcul en se rafraîchissant toutes les 2 s', async () => {
    vi.useFakeTimers();
    const { fixture, el } = creerTout({
      ...vue(rtSans),
      calculEnCours: true,
      filiereEnCalcul: 'RT',
    });
    expect(el.querySelector('.attente')!.textContent).toContain(
      'Un calcul de planning est en cours pour RT.',
    );
    expect(bouton(el, 'Générer le planning de RT').disabled).toBe(true);

    vi.advanceTimersByTime(2000);
    http.expectOne('/api/plannings').flush({ ...vue(rtSans), calculEnCours: true });
    fixture.detectChanges();
    expect(el.querySelector('.attente')!.textContent).toContain('pour une autre filière');

    vi.advanceTimersByTime(2000);
    http.expectOne('/api/plannings').flush(vue(rtAvec));
    fixture.detectChanges();
    expect(el.querySelector('.attente')).toBeNull();
    expect(bouton(el, 'Générer à nouveau le planning de RT').disabled).toBe(false);
    vi.advanceTimersByTime(5000);
    http.expectNone('/api/plannings');
  });

  it('dit en toutes lettres si la liste des jurés autorisés est enregistrée', async () => {
    const { el } = await creer(
      vue(rtSans, { ...rtSans, filiereId: 3, code: 'GL', juresAutorises: null }),
    );
    const infos = [...el.querySelectorAll('section.bloc')].map((s) =>
      s.textContent!.replace(/\s+/g, ' '),
    );
    expect(infos[0]).toContain('5 jurés autorisés dans la liste de la filière.');
    expect(infos[1]).toContain('Liste des jurés autorisés à enregistrer avant la génération');
    // La génération reste possible : c'est le serveur qui explique le refus.
    expect(bouton(el, 'Générer le planning de GL').disabled).toBe(false);
  });

  it('propose de choisir les jurés après un refus, puis relit les plannings', async () => {
    const sansListe = { ...rtSans, juresAutorises: null };
    const { fixture, el } = await creer(vue(sansListe));
    bouton(el, 'Générer le planning de RT').click();
    http.expectOne('/api/plannings/generer').flush(
      {
        detail:
          "Enregistrez d'abord la liste des jurés autorisés de RT (bouton « Jurés autorisés ») : " +
          'la génération en a besoin.',
      },
      { status: 409, statusText: 'Conflict' },
    );
    await fixture.whenStable();
    fixture.detectChanges();

    const enregistree = {
      code: 'RT',
      jures: [{ autorise: true }, { autorise: true }, { autorise: false }],
    };
    const ouvrir = vi
      .spyOn(TestBed.inject(MatDialog), 'open')
      .mockReturnValue({ afterClosed: () => of(enregistree as JuresFiliere) } as never);
    const alerte = el.querySelector('section.bloc [role=alert]')!;
    expect(alerte.textContent).toContain("Enregistrez d'abord la liste des jurés autorisés de RT");
    alerte.querySelector('button')!.click();

    expect(ouvrir.mock.calls[0][1]!.data).toEqual({ filiereId: 2, code: 'RT' });
    http.expectOne('/api/plannings').flush(vue(rtSans));
    fixture.detectChanges();
    expect(el.querySelector('section.bloc [role=alert]')).toBeNull();
    expect(el.textContent).toContain('5 jurés autorisés');
  });

  it('ouvre la liste des jurés depuis la carte et ne relit rien si on annule', async () => {
    const { el } = await creer(vue(rtSans));
    const ouvrir = vi
      .spyOn(TestBed.inject(MatDialog), 'open')
      .mockReturnValue({ afterClosed: () => of(undefined) } as never);
    bouton(el, 'Jurés autorisés de RT').click();

    expect(ouvrir).toHaveBeenCalledTimes(1);
    http.expectNone('/api/plannings');
  });

  it('signale par un texte et une icône un brouillon à régénérer', async () => {
    const { el } = await creer(
      vue({ ...rtAvec, planning: { ...rtAvec.planning!, aRegenerer: true } }),
    );
    const bandeau = el.querySelector('.a-regenerer')!;
    expect(bandeau.textContent).toContain(
      "La liste a changé depuis la génération ; aucun membre du brouillon n'en est sorti.",
    );
    expect(bandeau.querySelector('mat-icon')!.textContent).toBe('warning');

    TestBed.resetTestingModule();
    const autre = await creer(vue(rtAvec));
    expect(autre.el.querySelector('.a-regenerer')).toBeNull();
  });

  /** RT avec ces soutenances non placées seulement. */
  const avecNonPlacees = (...nonPlacees: NonPlaceeVue[]): PlanningFiliere => ({
    ...rtAvec,
    planning: { ...rtAvec.planning!, nonPlacees },
  });
  const base = rtAvec.planning!.nonPlacees[0];
  const connecter = (role: Session['utilisateur']['role']) =>
    sessionStorage.setItem(
      'pfe.session',
      JSON.stringify({
        jeton: 'jeton',
        expiration: new Date(Date.now() + 3_600_000).toISOString(),
        utilisateur: { id: 5, nom: 'Fictif', prenom: 'Compte', email: 'c@insta.example', role },
      } satisfies Session),
    );

  it('dit la cause en texte et avec une icône, le constat et que faire (US-43)', async () => {
    connecter('RESPONSABLE');
    const { el } = await creer(vue(rtAvec));
    const bloc = el.querySelector('.non-placees')!;

    const cause = bloc.querySelector('.cause')!;
    expect(cause.textContent).toContain('Bloquée : encadrant indisponible');
    expect(cause.querySelector('mat-icon')!.getAttribute('aria-hidden')).toBe('true');
    expect(bloc.querySelector('.constat')!.textContent).toContain('Sur 40 créneaux');
    expect(bloc.textContent).toContain('encadrant Hawa Ahmat');
    expect(bloc.textContent).toContain('Que faire :');
    expect(bloc.textContent).toContain("Demandez à Hawa Ahmat, l'encadrant");
    const periode = bloc.querySelector<HTMLAnchorElement>('a[href="/soutenances/periodes"]')!;
    expect(periode.textContent!.trim()).toBe('Modifier la période de RT');
    expect(bloc.textContent).toContain('Modifier la période supprime ce brouillon');
    expect(bloc.querySelector('a[href="/soutenances/disponibilites"]')).toBeNull();
    // Le rappel « générer à nouveau » n'est dit qu'une fois, pas sur chaque ligne.
    expect(bloc.querySelectorAll('.rappel')).toHaveLength(1);
    expect(bloc.querySelector('.rappel')!.textContent).toContain(
      'efface les ajustements faits à la main',
    );
  });

  it('ne donne le lien des salles qu’à l’administrateur', async () => {
    const salles: NonPlaceeVue = {
      ...base,
      cause: 'SALLES_PRISES_AILLEURS',
      blocagePrincipal: 'SALLES_PRISES_AILLEURS',
      repartition: [{ blocage: 'SALLES_PRISES_AILLEURS', creneaux: 40 }],
    };
    connecter('RESPONSABLE');
    const responsable = await creer(vue(avecNonPlacees(salles)));
    expect(responsable.el.querySelector('a[href="/admin/salles"]')).toBeNull();
    expect(responsable.el.textContent).toContain("Demandez à l'administrateur");

    TestBed.resetTestingModule();
    connecter('ADMINISTRATEUR');
    const admin = await creer(vue(avecNonPlacees(salles)));
    const lien = admin.el.querySelector<HTMLAnchorElement>('a[href="/admin/salles"]')!;
    expect(lien.textContent!.trim()).toBe('Gérer les salles');
  });

  it('propose à l’encadrant connecté de saisir ses disponibilités', async () => {
    connecter('RESPONSABLE');
    const { el } = await creer(vue(avecNonPlacees({ ...base, vousEtesEncadrant: true })));
    const lien = el.querySelector<HTMLAnchorElement>('a[href="/soutenances/disponibilites"]')!;
    expect(lien.textContent!.trim()).toBe('Saisir mes disponibilités');
  });

  it('ouvre la liste des jurés autorisés depuis le conseil', async () => {
    const jures: NonPlaceeVue = {
      ...base,
      cause: 'JURES_INSUFFISANTS',
      blocagePrincipal: 'JURES_INSUFFISANTS',
      repartition: [{ blocage: 'JURES_INSUFFISANTS', creneaux: 40 }],
    };
    const { el } = await creer(vue(avecNonPlacees(jures)));
    const ouvrir = vi
      .spyOn(TestBed.inject(MatDialog), 'open')
      .mockReturnValue({ afterClosed: () => of(undefined) } as never);

    const conseil = el.querySelector<HTMLButtonElement>('.conseils button')!;
    expect(conseil.textContent!.trim()).toBe('Jurés autorisés de RT');
    conseil.click();
    expect(ouvrir).toHaveBeenCalledTimes(1);
  });

  it('distingue une soutenance non placée dans ce brouillon et la place les causes démontrées d’abord', async () => {
    const concurrence: NonPlaceeVue = {
      ...base,
      projet: { ...base.projet, sujet: 'Messagerie interne' },
      motif:
        'Possible si on la considère seule, sur 1 créneau, mais il est occupé par ' +
        "d'autres soutenances de ce brouillon. Ce constat ne dit pas si un autre planning pourrait la placer.",
      cause: 'CONCURRENCE',
      blocagePrincipal: 'JURES_PRIS_BROUILLON',
      repartition: [{ blocage: 'JURES_PRIS_BROUILLON', creneaux: 1 }],
    };
    const { el } = await creer(vue(avecNonPlacees(concurrence, base)));

    const lignes = el.querySelectorAll('.liste-non-placees > li');
    expect(lignes[0].textContent).toContain('Supervision réseau');
    expect(lignes[1].querySelector('.cause')!.textContent).toContain(
      'Non placée dans ce brouillon',
    );
    expect(lignes[1].querySelector('mat-icon')!.textContent).toBe('info');
    expect(lignes[1].textContent).not.toContain('impossible');
  });

  it('conseille de générer à nouveau quand une place semble encore libre', async () => {
    const libre: NonPlaceeVue = {
      ...base,
      cause: 'PLACE_ENCORE_LIBRE',
      blocagePrincipal: null,
      repartition: [{ blocage: 'LIBRE', creneaux: 40 }],
    };
    const { el } = await creer(vue(avecNonPlacees(libre)));

    expect(el.querySelector('.cause')!.textContent).toContain(
      'Place encore libre dans ce brouillon',
    );
    expect(el.querySelector('.conseils')!.textContent).toContain('Générez à nouveau le brouillon');
  });

  it('affiche seul le motif d’un planning généré avant le diagnostic', async () => {
    const ancien: NonPlaceeVue = {
      ...base,
      motif: 'Aucune salle n’est libre sur les créneaux possibles.',
      cause: null,
      blocagePrincipal: null,
      repartition: [],
    };
    const { el } = await creer(vue(avecNonPlacees(ancien)));

    expect(el.querySelector('.constat')!.textContent).toContain('Aucune salle n’est libre');
    expect(el.querySelector('.non-placees .cause')).toBeNull();
    expect(el.querySelector('.conseils')).toBeNull();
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
      .flush(
        { detail: 'Aucune année universitaire n\u2019est active.' },
        { status: 409, statusText: 'Conflict' },
      );
    await fixture.whenStable();
    fixture.detectChanges();
    expect(
      (fixture.nativeElement as HTMLElement).querySelector('[role=alert]')!.textContent,
    ).toContain('Aucune année universitaire');
  });
  describe('déplacement d’une soutenance (US-44)', () => {
    const soutenance = rtAvec.planning!.soutenances[0];
    const deplacee: PlanningFiliere = {
      ...rtAvec,
      planning: {
        ...rtAvec.planning!,
        version: 4,
        ajustements: 1,
        deplacements: 1,
        placements: 0,
        dernierAjustement: { auteur: 'Brahim Oumar', date: '2026-12-26T21:05:00Z' },
        soutenances: [
          {
            ...soutenance,
            creneauId: 102,
            salleId: 12,
            heureDebut: '08:45:00',
            heureFin: '09:30:00',
            salle: 'Salle B',
            deplacee: true,
          },
        ],
      },
    };

    const choisir = (place: { creneauId: number; salleId: number } | undefined) =>
      vi
        .spyOn(TestBed.inject(MatDialog), 'open')
        .mockReturnValue({ afterClosed: () => of(place) } as never);

    async function rafraichir(fixture: { whenStable(): Promise<unknown>; detectChanges(): void }) {
      await fixture.whenStable();
      fixture.detectChanges();
    }

    it('déplace par le dialogue, avec la version affichée, et signale le déplacement', async () => {
      const { fixture, el } = await creer(vue(rtAvec));
      const ouvrir = choisir({ creneauId: 102, salleId: 12 });
      const notification = vi.spyOn(TestBed.inject(MatSnackBar), 'open');
      const annonce = vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce');
      bouton(el, 'Déplacer la soutenance « Portail client »').click();

      expect(ouvrir.mock.calls[0][1]!.data).toEqual({ planningId: 50, code: 'RT', soutenance });
      const req = http.expectOne({ method: 'PUT', url: '/api/plannings/50/soutenances/7/place' });
      expect(req.request.body).toEqual({ creneauId: 102, salleId: 12, version: 3 });
      req.flush(deplacee);
      await rafraichir(fixture);

      const texte = '« Portail client » déplacée au lundi 14 juin à 08:45, Salle B.';
      expect(notification.mock.calls[0][0]).toBe(texte);
      expect(annonce).toHaveBeenCalledWith(texte);
      expect(el.querySelector('tbody tr')!.textContent).toContain('Déplacée à la main');
      expect(el.querySelector('.ajustements')!.textContent).toContain(
        '1 déplacement fait à la main depuis la génération ; le dernier par Brahim Oumar',
      );
      // Le constat des non placées date d'avant le déplacement : c'est dit.
      expect(el.querySelector('.rappel')!.textContent).toContain("n'est pas recalculé");
    });

    it('n’envoie rien si le dialogue est annulé ou si la place ne change pas', async () => {
      const { el } = await creer(vue(rtAvec));
      const annule = choisir(undefined);
      bouton(el, 'Déplacer la soutenance « Portail client »').click();
      vi.restoreAllMocks();
      const memePlace = choisir({ creneauId: 101, salleId: 11 });
      bouton(el, 'Déplacer la soutenance « Portail client »').click();

      expect(annule).toHaveBeenCalledTimes(1);
      expect(memePlace).toHaveBeenCalledTimes(1);
      expect(http.match({ method: 'PUT' })).toEqual([]);
    });

    it('affiche la raison d’un refus du serveur', async () => {
      const { fixture, el } = await creer(vue(rtAvec));
      choisir({ creneauId: 102, salleId: 12 });
      bouton(el, 'Déplacer la soutenance « Portail client »').click();
      http
        .expectOne({ method: 'PUT' })
        .flush(
          { detail: 'Salle prise par une autre filière à cette heure.' },
          { status: 409, statusText: 'Conflict' },
        );
      await rafraichir(fixture);

      expect(el.querySelector('section.bloc [role=alert]')!.textContent).toContain(
        'Déplacement refusé. Salle prise par une autre filière à cette heure.',
      );
    });

    it('ne double pas « Déplacement refusé » quand le serveur le dit déjà', async () => {
      const { fixture, el } = await creer(vue(rtAvec));
      choisir({ creneauId: 102, salleId: 12 });
      bouton(el, 'Déplacer la soutenance « Portail client »').click();
      http.expectOne({ method: 'PUT' }).flush(
        {
          detail: 'Déplacement refusé : C-04 : la salle 12 accueille deux soutenances à la fois.',
        },
        { status: 409, statusText: 'Conflict' },
      );
      await rafraichir(fixture);

      expect(el.querySelector('section.bloc [role=alert]')!.textContent!.trim()).toMatch(
        /^Déplacement refusé : C-04/,
      );
    });

    it('relit le planning quand il a changé ailleurs entre-temps', async () => {
      const { fixture } = await creer(vue(rtAvec));
      const notification = vi.spyOn(TestBed.inject(MatSnackBar), 'open');
      choisir({ creneauId: 102, salleId: 12 });
      bouton(fixture.nativeElement, 'Déplacer la soutenance « Portail client »').click();
      const message =
        'Le planning de RT a changé depuis votre affichage (dernier ajustement par Brahim Oumar ' +
        'à 21 h 05) : la page va se recharger.';
      http
        .expectOne({ method: 'PUT' })
        .flush({ detail: message }, { status: 409, statusText: 'Conflict' });

      expect(notification.mock.calls[0][0]).toBe(message);
      http.expectOne('/api/plannings').flush(vue(deplacee));
      await rafraichir(fixture);
      expect((fixture.nativeElement as HTMLElement).querySelector('[role=alert]')).toBeNull();
    });

    it('avertit que générer à nouveau efface les ajustements', async () => {
      const { el } = await creer(vue(deplacee));
      const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
      bouton(el, 'Générer à nouveau le planning de RT').click();
      expect(confirmation.mock.calls[0][0].message).toContain(
        "L'ajustement fait à la main sera perdu. Continuer ?",
      );

      const deux = {
        ...deplacee,
        planning: { ...deplacee.planning!, ajustements: 2, deplacements: 1 },
      };
      TestBed.resetTestingModule();
      const autre = await creer(vue(deux));
      bouton(autre.el, 'Générer à nouveau le planning de RT').click();
      expect(confirmation.mock.calls[1][0].message).toContain(
        'Les 2 ajustements faits à la main seront perdus.',
      );
    });

    it('ne propose aucun déplacement pour un planning publié', async () => {
      const publie: PlanningFiliere = {
        ...rtAvec,
        planning: {
          ...rtAvec.planning!,
          soutenances: [{ ...soutenance, statut: 'PLANIFIEE' }],
        },
      };
      const { fixture, el } = await creer(vue(publie), true);
      expect(bouton(el, 'Déplacer la soutenance « Portail client »')).toBeNull();
      expect(fixture.debugElement.query(By.directive(GrillePlanning))).toBeNull();
    });

    it('montre la grille à partir de 960 px seulement et y traite le dépôt', async () => {
      const etroit = await creer(vue(rtAvec));
      expect(etroit.fixture.debugElement.query(By.directive(GrillePlanning))).toBeNull();

      TestBed.resetTestingModule();
      const { fixture } = await creer(vue(rtAvec), true);
      const grille = fixture.debugElement.query(By.directive(GrillePlanning));
      expect(grille).not.toBeNull();
      (grille.componentInstance as GrillePlanning).deposer.emit({
        soutenance,
        creneauId: 102,
        salleId: 11,
      });
      const req = http.expectOne({ method: 'PUT', url: '/api/plannings/50/soutenances/7/place' });
      expect(req.request.body).toEqual({ creneauId: 102, salleId: 11, version: 3 });
      req.flush(deplacee);
    });
    describe('écart des pénalités et focus au clavier', () => {
      const qualite = (total: number) => ({
        equilibre: 0,
        trous: 0,
        specialite: 0,
        salles: 0,
        total,
      });
      const avec = (
        avant: number | null,
        apres: number | null,
      ): [PlanningFiliere, PlanningFiliere] => [
        {
          ...rtAvec,
          planning: { ...rtAvec.planning!, qualite: avant === null ? null : qualite(avant) },
        },
        {
          ...deplacee,
          planning: { ...deplacee.planning!, qualite: apres === null ? null : qualite(apres) },
        },
      ];
      const place = '« Portail client » déplacée au lundi 14 juin à 08:45, Salle B.';

      for (const [avant, apres, affiche, lu] of [
        [
          11,
          13,
          ' Pénalités : total 11 → 13 (moins bien).',
          ' Pénalités : total passé de 11 à 13, moins bien.',
        ],
        [
          13,
          11,
          ' Pénalités : total 13 → 11 (mieux).',
          ' Pénalités : total passé de 13 à 11, mieux.',
        ],
        [11, 11, ' Pénalités : total 11 → 11 (inchangé).', ' Pénalités inchangées : total 11.'],
        [null, 9, '', ''],
      ] as const) {
        it(`annonce l'écart des pénalités ${avant} → ${apres}`, async () => {
          const [debut, fin] = avec(avant, apres);
          const { fixture, el } = await creer(vue(debut));
          const notification = vi.spyOn(TestBed.inject(MatSnackBar), 'open');
          const annonce = vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce');
          choisir({ creneauId: 102, salleId: 12 });
          bouton(el, 'Déplacer la soutenance « Portail client »').click();
          http.expectOne({ method: 'PUT' }).flush(fin);
          await rafraichir(fixture);

          expect(notification.mock.calls[0][0]).toBe(place + affiche);
          expect(annonce).toHaveBeenCalledWith(place + lu);
        });
      }

      const focalise = () => document.activeElement as HTMLElement;

      it('rend le focus au bouton « Déplacer » de la soutenance après un succès', async () => {
        // Une autre soutenance passe devant : la ligne de « Portail client » change de place.
        const autre = {
          ...rtAvec.planning!.soutenances[0],
          id: 8,
          projet: { ...soutenance.projet, sujet: 'Annuaire' },
        };
        const { fixture, el } = await creer(vue(rtAvec));
        choisir({ creneauId: 102, salleId: 12 });
        const declencheur = bouton(el, 'Déplacer la soutenance « Portail client »');
        declencheur.focus();
        declencheur.click();
        // Pendant l'envoi, le bouton reste là, désactivé mais focalisable.
        fixture.detectChanges();
        expect(declencheur.getAttribute('aria-disabled')).toBe('true');
        expect(focalise()).toBe(declencheur);
        http.expectOne({ method: 'PUT' }).flush({
          ...deplacee,
          planning: {
            ...deplacee.planning!,
            soutenances: [autre, ...deplacee.planning!.soutenances],
          },
        });
        await rafraichir(fixture);

        expect(el.querySelectorAll('tbody tr')[1].textContent).toContain('Portail client');
        expect(focalise().getAttribute('data-soutenance')).toBe('7');
        expect(focalise().getAttribute('aria-disabled')).not.toBe('true');
      });

      it('rend le focus au bouton « Déplacer » après un refus', async () => {
        const { fixture, el } = await creer(vue(rtAvec));
        choisir({ creneauId: 102, salleId: 12 });
        bouton(el, 'Déplacer la soutenance « Portail client »').click();
        (document.body as HTMLElement).focus();
        http
          .expectOne({ method: 'PUT' })
          .flush(
            { detail: 'Salle prise par une autre filière à cette heure.' },
            { status: 409, statusText: 'Conflict' },
          );
        await rafraichir(fixture);

        expect(focalise().getAttribute('data-soutenance')).toBe('7');
      });

      it('met le focus sur le titre de la filière si la soutenance n’existe plus', async () => {
        const { fixture, el } = await creer(vue(rtAvec));
        choisir({ creneauId: 102, salleId: 12 });
        bouton(el, 'Déplacer la soutenance « Portail client »').click();
        http.expectOne({ method: 'PUT' }).flush(
          {
            detail:
              'Ce planning n’existe plus : il a été généré à nouveau ou supprimé : la page va se recharger.',
          },
          { status: 409, statusText: 'Conflict' },
        );
        http
          .expectOne('/api/plannings')
          .flush(vue({ ...rtAvec, planning: { ...rtAvec.planning!, soutenances: [] } }));
        await rafraichir(fixture);

        expect(focalise().id).toBe('titre-2');
        expect(focalise().getAttribute('tabindex')).toBe('-1');
      });

      it('ne déplace pas le focus après un dépôt à la souris', async () => {
        const { fixture } = await creer(vue(rtAvec), true);
        const grille = fixture.debugElement.query(By.directive(GrillePlanning));
        (grille.componentInstance as GrillePlanning).deposer.emit({
          soutenance,
          creneauId: 102,
          salleId: 11,
        });
        http.expectOne({ method: 'PUT' }).flush(deplacee);
        await rafraichir(fixture);

        expect(focalise().getAttribute('data-soutenance')).toBeNull();
      });
    });
  });

  describe('changement d’un membre du jury (US-76)', () => {
    const soutenance = rtAvec.planning!.soutenances[0];
    const zara: ChoixJure = {
      utilisateurId: 3,
      nom: 'Zara Issa',
      jurys: 0,
      actuel: false,
      possible: true,
      echange: null,
      raison: null,
    };
    const modifie: PlanningFiliere = {
      ...rtAvec,
      planning: {
        ...rtAvec.planning!,
        version: 4,
        ajustements: 1,
        dernierAjustement: { auteur: 'Brahim Oumar', date: '2026-12-26T21:05:00Z' },
        soutenances: [
          {
            ...soutenance,
            juryModifie: true,
            placeeALaMain: false,
            jury: [
              { role: 'PRESIDENT', nom: 'Zara Issa', horsListe: false },
              { role: 'RAPPORTEUR', nom: 'Moussa Abakar', horsListe: false },
              { role: 'EXAMINATEUR', nom: 'Idriss Saleh', horsListe: false },
            ],
          },
        ],
      },
    };
    const remplacerHawa = 'Remplacer Hawa Ahmat, président de « Portail client »';

    const choisir = (choisi: ChoixJure | undefined) =>
      vi
        .spyOn(TestBed.inject(MatDialog), 'open')
        .mockReturnValue({ afterClosed: () => of(choisi) } as never);

    async function rafraichir(fixture: { whenStable(): Promise<unknown>; detectChanges(): void }) {
      await fixture.whenStable();
      fixture.detectChanges();
    }

    const focalise = () => document.activeElement as HTMLElement;

    it('propose « Remplacer » pour chaque membre sauf l’encadrant', async () => {
      const interne: PlanningFiliere = {
        ...rtAvec,
        planning: {
          ...rtAvec.planning!,
          soutenances: [
            {
              ...soutenance,
              jury: [
                { role: 'PRESIDENT', nom: 'Hawa Ahmat', horsListe: false },
                { role: 'RAPPORTEUR', nom: 'Moussa Abakar', horsListe: false },
                { role: 'ENCADRANT', nom: 'Khalil Adoum', horsListe: false },
              ],
            },
          ],
        },
      };
      const { el } = await creer(vue(interne));
      const boutons = [...el.querySelectorAll('button.remplacer')].map((b) =>
        b.getAttribute('data-membre'),
      );
      expect(boutons).toEqual(['7-PRESIDENT', '7-RAPPORTEUR']);
    });

    it('remplace par le dialogue, avec la version affichée, et rend le focus', async () => {
      const { fixture, el } = await creer(vue(rtAvec));
      const ouvrir = choisir(zara);
      const notification = vi.spyOn(TestBed.inject(MatSnackBar), 'open');
      const annonce = vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce');
      const declencheur = bouton(el, remplacerHawa);
      declencheur.focus();
      declencheur.click();

      expect(ouvrir.mock.calls[0][1]!.data).toEqual({
        planningId: 50,
        code: 'RT',
        soutenance,
        role: 'PRESIDENT',
      });
      const req = http.expectOne({
        method: 'PUT',
        url: '/api/plannings/50/soutenances/7/jury/PRESIDENT',
      });
      expect(req.request.body).toEqual({ utilisateurId: 3, version: 3 });
      fixture.detectChanges();
      expect(declencheur.getAttribute('aria-disabled')).toBe('true');
      req.flush(modifie);
      await rafraichir(fixture);

      const texte = 'Jury de « Portail client » : Zara Issa remplace Hawa Ahmat comme président.';
      expect(notification.mock.calls[0][0]).toBe(texte);
      expect(annonce).toHaveBeenCalledWith(texte);
      expect(el.querySelector('tbody tr')!.textContent).toContain('Jury modifié à la main');
      expect(el.querySelector('.jury-modifie mat-icon')!.textContent).toBe('edit');
      expect(el.querySelector('.ajustements')!.textContent).toContain(
        '1 changement de jury fait à la main depuis la génération',
      );
      // Aucun déplacement : le constat des non placées n'est pas mis en doute.
      expect(el.querySelector('.rappel')!.textContent).not.toContain("n'est pas recalculé");
      expect(focalise().getAttribute('data-membre')).toBe('7-PRESIDENT');
    });

    it('annonce un échange de rôles avec l’écart des pénalités', async () => {
      const qualite = (total: number) => ({
        equilibre: 0,
        trous: 0,
        specialite: 0,
        salles: 0,
        total,
      });
      const { fixture, el } = await creer(
        vue({ ...rtAvec, planning: { ...rtAvec.planning!, qualite: qualite(5) } }),
      );
      choisir({ ...zara, nom: 'Moussa Abakar', utilisateurId: 2, echange: 'RAPPORTEUR' });
      const notification = vi.spyOn(TestBed.inject(MatSnackBar), 'open');
      bouton(el, remplacerHawa).click();
      http
        .expectOne({ method: 'PUT' })
        .flush({ ...modifie, planning: { ...modifie.planning!, qualite: qualite(5) } });
      await rafraichir(fixture);

      expect(notification.mock.calls[0][0]).toBe(
        'Jury de « Portail client » : Moussa Abakar devient président et Hawa Ahmat rapporteur.' +
          ' Pénalités : total 5 → 5 (inchangé).',
      );
    });

    it('n’envoie rien si le dialogue est annulé', async () => {
      const { el } = await creer(vue(rtAvec));
      choisir(undefined);
      bouton(el, remplacerHawa).click();
      expect(http.match({ method: 'PUT' })).toEqual([]);
    });

    it('affiche la raison d’un refus, sans doubler le préfixe, et rend le focus', async () => {
      const { fixture, el } = await creer(vue(rtAvec));
      choisir(zara);
      bouton(el, remplacerHawa).click();
      (document.body as HTMLElement).focus();
      http
        .expectOne({ method: 'PUT' })
        .flush(
          { detail: "Zara Issa n'est pas disponible à cette heure." },
          { status: 409, statusText: 'Conflict' },
        );
      await rafraichir(fixture);
      expect(el.querySelector('section.bloc [role=alert]')!.textContent).toContain(
        "Remplacement refusé. Zara Issa n'est pas disponible à cette heure.",
      );
      expect(focalise().getAttribute('data-membre')).toBe('7-PRESIDENT');

      vi.restoreAllMocks();
      choisir({ ...zara, echange: 'RAPPORTEUR' });
      bouton(el, remplacerHawa).click();
      http.expectOne({ method: 'PUT' }).flush(
        {
          detail: 'Échange refusé : C-02 : le jury ne compte pas 3 membres distincts (projet 4).',
        },
        { status: 409, statusText: 'Conflict' },
      );
      await rafraichir(fixture);
      expect(el.querySelector('section.bloc [role=alert]')!.textContent!.trim()).toMatch(
        /^Échange refusé : C-02/,
      );
    });

    it('relit le planning quand il a changé ailleurs entre-temps', async () => {
      const { fixture } = await creer(vue(rtAvec));
      choisir(zara);
      bouton(fixture.nativeElement, remplacerHawa).click();
      http.expectOne({ method: 'PUT' }).flush(
        {
          detail:
            'Le planning de RT a changé depuis votre affichage (dernier ajustement par Brahim ' +
            'Oumar à 21 h 05) : la page va se recharger.',
        },
        { status: 409, statusText: 'Conflict' },
      );
      http.expectOne('/api/plannings').flush(vue(modifie));
      await rafraichir(fixture);
      expect(focalise().getAttribute('data-membre')).toBe('7-PRESIDENT');
    });

    it('signale en texte et par une icône un membre hors liste', async () => {
      const horsListe: PlanningFiliere = {
        ...rtAvec,
        planning: {
          ...rtAvec.planning!,
          horsListe: 1,
          soutenances: [
            {
              ...soutenance,
              jury: [{ ...soutenance.jury[0], horsListe: true }, ...soutenance.jury.slice(1)],
            },
          ],
        },
      };
      const { el } = await creer(vue(horsListe));
      const marque = el.querySelector('.hors-liste')!;
      expect(marque.textContent!.replace(/\s+/g, ' ').trim()).toBe(
        'warning hors de la liste des jurés autorisés actifs',
      );
      expect(el.querySelectorAll('.hors-liste')).toHaveLength(1);
      expect(el.querySelector('.a-regenerer')!.textContent).toContain(
        "1 membre du jury n'est plus dans la liste des jurés autorisés actifs : remplacez-le ou " +
          'générez à nouveau.',
      );
    });

    it('sous 600 px, montre une carte par soutenance avec son jury et ses boutons', async () => {
      const { fixture, el } = await creer(vue(rtAvec), false, true);
      expect(el.querySelector('table')).toBeNull();
      const carte = el.querySelector('ul.cartes > li')!;
      expect(carte.textContent).toContain('Portail client');
      expect(carte.textContent).toContain('Salle A');
      expect(carte.querySelectorAll('button.remplacer')).toHaveLength(3);
      expect(carte.querySelector('button.deplacer')).not.toBeNull();

      choisir(zara);
      bouton(el, remplacerHawa).click();
      http.expectOne({ method: 'PUT' }).flush(modifie);
      await rafraichir(fixture);
      expect(el.querySelector('ul.cartes')!.textContent).toContain('Jury modifié à la main');
      expect(focalise().getAttribute('data-membre')).toBe('7-PRESIDENT');
    });

    it('ne propose aucun remplacement pour un planning publié', async () => {
      const publie: PlanningFiliere = {
        ...rtAvec,
        planning: { ...rtAvec.planning!, soutenances: [{ ...soutenance, statut: 'PLANIFIEE' }] },
      };
      const { el } = await creer(vue(publie));
      expect(el.querySelector('button.remplacer')).toBeNull();
    });
  });

  describe('placement d’une soutenance non placée (US-77)', () => {
    const nonPlacee = rtAvec.planning!.nonPlacees[0];
    const placerSupervision = 'Placer à la main la soutenance « Supervision réseau »';
    const demande: DemandePlacement = {
      creneauId: 102,
      salleId: 12,
      jury: { PRESIDENT: 3, RAPPORTEUR: 2 },
    };
    const qualite = (total: number) => ({
      equilibre: 0,
      trous: 0,
      specialite: 0,
      salles: 0,
      total,
    });
    const avant: PlanningFiliere = {
      ...rtAvec,
      planning: { ...rtAvec.planning!, qualite: qualite(5) },
    };
    const place: PlanningFiliere = {
      ...rtAvec,
      planning: {
        ...rtAvec.planning!,
        version: 4,
        qualite: qualite(7),
        ajustements: 1,
        placements: 1,
        dernierAjustement: { auteur: 'Brahim Oumar', date: '2026-12-27T21:05:00Z' },
        nonPlacees: [],
        soutenances: [
          ...rtAvec.planning!.soutenances,
          {
            ...rtAvec.planning!.soutenances[0],
            id: 8,
            heureDebut: '08:45:00',
            heureFin: '09:30:00',
            salle: 'Salle B',
            creneauId: 102,
            salleId: 12,
            placeeALaMain: true,
            projet: nonPlacee.projet,
          },
        ],
      },
    };

    const choisir = (rendu: DemandePlacement | undefined) =>
      vi
        .spyOn(TestBed.inject(MatDialog), 'open')
        .mockReturnValue({ afterClosed: () => of(rendu) } as never);

    async function rafraichir(fixture: { whenStable(): Promise<unknown>; detectChanges(): void }) {
      await fixture.whenStable();
      fixture.detectChanges();
    }

    const focalise = () => document.activeElement as HTMLElement;

    it('propose « Placer à la main », sauf pour un projet abandonné ou un planning publié', async () => {
      const { el } = await creer(vue(rtAvec));
      expect(bouton(el, placerSupervision).getAttribute('data-placer')).toBe('7');
      TestBed.resetTestingModule();

      const abandonne: PlanningFiliere = {
        ...rtAvec,
        planning: { ...rtAvec.planning!, nonPlacees: [{ ...nonPlacee, abandonne: true }] },
      };
      const { el: el2 } = await creer(vue(abandonne));
      expect(el2.querySelector('button.placer')).toBeNull();
      expect(el2.querySelector('.abandonne span')!.textContent!.replace(/\s+/g, ' ').trim()).toBe(
        'Projet abandonné depuis la génération : sa soutenance ne se place pas.',
      );
      TestBed.resetTestingModule();

      const publie: PlanningFiliere = {
        ...rtAvec,
        planning: {
          ...rtAvec.planning!,
          soutenances: rtAvec.planning!.soutenances.map((x) => ({
            ...x,
            statut: 'PLANIFIEE' as const,
          })),
        },
      };
      const { el: el3 } = await creer(vue(publie));
      expect(el3.querySelector('button.placer')).toBeNull();
    });

    it('place par le dialogue, avec la version affichée, et rend le focus à la soutenance placée', async () => {
      const { fixture, el } = await creer(vue(avant));
      const ouvrir = choisir(demande);
      const notification = vi.spyOn(TestBed.inject(MatSnackBar), 'open');
      const annonce = vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce');
      const declencheur = bouton(el, placerSupervision);
      declencheur.focus();
      declencheur.click();

      expect(ouvrir.mock.calls[0][1]!.data).toEqual({ planningId: 50, code: 'RT', nonPlacee });
      const req = http.expectOne({
        method: 'POST',
        url: '/api/plannings/50/non-placees/7/placement',
      });
      expect(req.request.body).toEqual({ ...demande, version: 3 });
      req.flush(place);
      await rafraichir(fixture);

      const texte = '« Supervision réseau » placée au lundi 14 juin à 08:45, Salle B.';
      expect(notification.mock.calls[0][0]).toBe(
        `${texte} Pénalités : total 5 → 7 (une soutenance de plus).`,
      );
      expect(annonce).toHaveBeenCalledWith(
        `${texte} Pénalités : total passé de 5 à 7, avec une soutenance de plus.`,
      );
      expect(el.querySelector('.placee')!.textContent!.replace(/\s+/g, ' ').trim()).toBe(
        'edit Placée à la main',
      );
      expect(el.querySelector('.ajustements')!.textContent).toContain(
        '1 placement fait à la main depuis la génération',
      );
      expect(el.querySelector('.non-placees')).toBeNull();
      expect(focalise().getAttribute('data-soutenance')).toBe('8');
    });

    it('n’envoie rien si le dialogue est annulé', async () => {
      const { el } = await creer(vue(rtAvec));
      choisir(undefined);
      bouton(el, placerSupervision).click();
      expect(http.match({ method: 'POST' })).toEqual([]);
    });

    it('affiche la raison d’un refus en tête du planning et rend le focus à « Placer à la main »', async () => {
      const { fixture, el } = await creer(vue(rtAvec));
      choisir(demande);
      bouton(el, placerSupervision).click();
      (document.body as HTMLElement).focus();
      http
        .expectOne({ method: 'POST' })
        .flush(
          { detail: "Zara Issa n'est pas disponible à cette heure." },
          { status: 409, statusText: 'Conflict' },
        );
      await rafraichir(fixture);
      expect(el.querySelector('section.bloc [role=alert]')!.textContent).toContain(
        "Placement refusé. Zara Issa n'est pas disponible à cette heure.",
      );
      expect(focalise().getAttribute('data-placer')).toBe('7');
    });

    it('relit le planning quand la soutenance vient d’être placée par quelqu’un d’autre', async () => {
      const { fixture } = await creer(vue(rtAvec));
      choisir(demande);
      bouton(fixture.nativeElement, placerSupervision).click();
      http.expectOne({ method: 'POST' }).flush(
        {
          detail:
            '« Supervision réseau » vient d’être placée par Brahim Oumar à 21 h 05 : la page va se ' +
            'recharger.',
        },
        { status: 409, statusText: 'Conflict' },
      );
      http.expectOne('/api/plannings').flush(vue(place));
      await rafraichir(fixture);
      // Le bouton n'existe plus : le focus va au titre de la filière.
      expect(focalise().id).toBe('titre-2');
    });
  });

  describe('publication du planning (US-45)', () => {
    const publierRt = 'Publier le planning de RT';
    const publie: PlanningFiliere = {
      ...rtAvec,
      planning: {
        ...rtAvec.planning!,
        version: 4,
        publication: { auteur: 'Brahim Oumar', date: '2026-12-27T21:05:00Z' },
        soutenances: rtAvec.planning!.soutenances.map((x) => ({
          ...x,
          statut: 'PLANIFIEE' as const,
        })),
      },
    };
    const texte = (e: Element) => e.textContent!.replace(/\s+/g, ' ').trim();
    const choisir = (rendu: ResultatPublierDialog | undefined) =>
      vi
        .spyOn(TestBed.inject(MatDialog), 'open')
        .mockReturnValue({ afterClosed: () => of(rendu) } as never);

    async function rafraichir(fixture: { whenStable(): Promise<unknown>; detectChanges(): void }) {
      await fixture.whenStable();
      fixture.detectChanges();
    }

    const focalise = () => document.activeElement as HTMLElement;

    /** Sous un planning publié, l'état des convocations (US-78) : pas encore envoyées. */
    async function convocationsNonEnvoyees(fixture: {
      whenStable(): Promise<unknown>;
      detectChanges(): void;
    }) {
      http.expectOne('/api/plannings/50/convocations').flush({
        planningId: 50,
        version: 4,
        apercu: { jures: 3, etudiants: 2, externes: 0, avis: 2, nonConvoques: [] },
        envoi: null,
      });
      await rafraichir(fixture);
    }

    it('propose « Publier » sur un brouillon et dit ce que fait « Placer à la main »', async () => {
      const { el } = await creer(vue(rtAvec));
      expect(bouton(el, publierRt).getAttribute('data-publier')).toBe('2');
      expect(texte(el.querySelector('.rappel')!)).toBe(
        'Constat établi lors de la génération, avec les données de ce moment-là. « Placer à la ' +
          "main » cherche une place avec les données d'aujourd'hui, nouvelles disponibilités, " +
          'jurés et salles compris ; générer à nouveau recalcule tout le brouillon, mais efface les ' +
          'ajustements faits à la main.',
      );
    });

    it('publié, le planning dit qui l’a publié et ne propose plus ni génération ni ajustement', async () => {
      const { fixture, el } = await creer(vue(publie));
      await convocationsNonEnvoyees(fixture);
      // US-78 : les convocations ne partent que sur demande.
      expect(texte(el.querySelector('[data-convocations="50"]')!)).toContain(
        'Convocations non envoyées.',
      );
      expect(el.querySelector('button[data-convoquer="50"]')).not.toBeNull();
      expect(texte(el.querySelector('.publie span')!)).toMatch(
        /^Planning publié le 27 décembre 2026 à \d\d:05 par Brahim Oumar : il ne se modifie plus\. Pour corriger un imprévu, retirez sa publication\.$/,
      );
      expect(el.querySelector('.publie mat-icon')!.textContent).toBe('lock');
      expect(el.querySelector('button[data-publier]')).toBeNull();
      expect(
        el.querySelector('button[aria-label="Générer à nouveau le planning de RT"]'),
      ).toBeNull();
      expect(el.querySelector('button.deplacer, button.remplacer, button.placer')).toBeNull();
      expect(texte(el.querySelector('p.meta strong')!)).toBe('Publié');
      expect(texte(el.querySelector('.rappel')!)).toBe(
        'Ce planning est publié : ces soutenances ne sont pas planifiées.',
      );
      expect(el.querySelector('.conseils')).toBeNull();
    });

    it('publie après le dialogue, avec la version vérifiée, et met le focus sur la mention', async () => {
      const { fixture, el } = await creer(vue(rtAvec));
      const ouvrir = choisir({ action: 'publier', version: 3, nonPlaceesConfirmees: [7] });
      const notification = vi.spyOn(TestBed.inject(MatSnackBar), 'open');
      const annonce = vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce');
      bouton(el, publierRt).click();

      expect(ouvrir.mock.calls[0][1]!.data).toEqual({ planningId: 50, code: 'RT' });
      const req = http.expectOne({ method: 'POST', url: '/api/plannings/50/publication' });
      expect(req.request.body).toEqual({ version: 3, nonPlaceesConfirmees: [7] });
      req.flush(publie);
      await rafraichir(fixture);
      await convocationsNonEnvoyees(fixture);

      const message = 'Planning de RT publié : 1 soutenance planifiée, 1 non planifiée.';
      expect(notification.mock.calls[0][0]).toBe(message);
      expect(annonce).toHaveBeenCalledWith(message);
      expect(focalise().id).toBe('publication-2');
    });

    it('affiche un refus sans doubler le préfixe et rend le focus à « Publier »', async () => {
      const { fixture, el } = await creer(vue(rtAvec));
      choisir({ action: 'publier', version: 3, nonPlaceesConfirmees: [7] });
      bouton(el, publierRt).click();
      (document.body as HTMLElement).focus();
      const refus =
        'Publication refusée : un problème reste à corriger. « Annuaire LDAP » : Salle B a été ' +
        'désactivée.';
      http
        .expectOne({ method: 'POST' })
        .flush({ detail: refus }, { status: 409, statusText: 'Conflict' });
      await rafraichir(fixture);
      expect(texte(el.querySelector('section.bloc [role=alert]')!)).toBe(refus);
      expect(focalise().getAttribute('data-publier')).toBe('2');
    });

    it('mène à la soutenance d’un blocage, sans rien envoyer', async () => {
      const { fixture, el } = await creer(vue(rtAvec));
      choisir({ action: 'aller', soutenanceId: 7 });
      bouton(el, publierRt).click();
      await rafraichir(fixture);
      expect(http.match({ method: 'POST' })).toEqual([]);
      expect(focalise().getAttribute('data-soutenance')).toBe('7');
    });

    it('n’envoie rien si le dialogue est fermé', async () => {
      const { el } = await creer(vue(rtAvec));
      choisir(undefined);
      bouton(el, publierRt).click();
      expect(http.match({ method: 'POST' })).toEqual([]);
    });

    describe('export en PDF (US-46)', () => {
      const exporterRt = 'Exporter en PDF le planning de RT';
      const nonPlacee = publie.planning!.nonPlacees[0];
      const avec = (nonPlacees: NonPlaceeVue[]): PlanningFiliere => ({
        ...publie,
        planning: { ...publie.planning!, nonPlacees },
      });

      it('propose « Exporter en PDF » sur un planning publié seulement', async () => {
        const { fixture, el } = await creer(vue(avec([])));
        await convocationsNonEnvoyees(fixture);
        const b = bouton(el, exporterRt);
        expect(b.getAttribute('data-pdf')).toBe('2');
        expect(texte(b)).toBe('picture_as_pdf Exporter en PDF');
        // Sans soutenance non placée, rien à signaler.
        expect(b.getAttribute('aria-describedby')).toBeNull();
        expect(el.querySelector('#hors-pdf-2')).toBeNull();
        TestBed.resetTestingModule();
        const brouillon = await creer(vue(rtAvec));
        expect(brouillon.el.querySelector('button[data-pdf]')).toBeNull();
      });

      it('dit près du bouton combien de soutenances non placées manquent au PDF, au singulier', async () => {
        const { fixture, el } = await creer(vue(avec([nonPlacee])));
        await convocationsNonEnvoyees(fixture);
        expect(texte(el.querySelector('#hors-pdf-2 span')!)).toBe(
          '1 soutenance non placée ne figure pas dans le PDF.',
        );
        expect(el.querySelector('#hors-pdf-2 mat-icon')!.getAttribute('aria-hidden')).toBe('true');
        expect(bouton(el, exporterRt).getAttribute('aria-describedby')).toBe('hors-pdf-2');
      });

      it('et au pluriel', async () => {
        const { fixture, el } = await creer(
          vue(avec([nonPlacee, { ...nonPlacee, projetId: 8 }, { ...nonPlacee, projetId: 9 }])),
        );
        await convocationsNonEnvoyees(fixture);
        expect(texte(el.querySelector('#hors-pdf-2 span')!)).toBe(
          '3 soutenances non placées ne figurent pas dans le PDF.',
        );
      });

      it('télécharge le PDF sous le nom donné par le serveur et l’annonce', async () => {
        URL.createObjectURL = vi.fn(() => 'blob:planning');
        URL.revokeObjectURL = vi.fn();
        const clic = vi
          .spyOn(HTMLAnchorElement.prototype, 'click')
          .mockImplementation(() => undefined);
        const { fixture, el } = await creer(vue(avec([nonPlacee])));
        await convocationsNonEnvoyees(fixture);
        const annonce = vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce');
        bouton(el, exporterRt).click();
        fixture.detectChanges();
        // Pendant la création, le bouton le dit et ne relance rien.
        expect(texte(bouton(el, exporterRt))).toBe('picture_as_pdf Création du PDF…');
        bouton(el, exporterRt).click();

        const req = http.expectOne({ method: 'GET', url: '/api/plannings/50/pdf' });
        expect(req.request.responseType).toBe('blob');
        req.flush(new Blob(['%PDF']), {
          headers: { 'Content-Disposition': 'attachment; filename="planning-RT-2026-2027.pdf"' },
        });
        await rafraichir(fixture);
        expect(clic).toHaveBeenCalledTimes(1);
        expect((clic.mock.contexts[0] as HTMLAnchorElement).download).toBe(
          'planning-RT-2026-2027.pdf',
        );
        expect(annonce).toHaveBeenCalledWith('PDF du planning de RT téléchargé.', 'polite');
        expect(texte(bouton(el, exporterRt))).toBe('picture_as_pdf Exporter en PDF');
        clic.mockRestore();
      });

      it('affiche la raison d’un refus et rend le focus au bouton', async () => {
        const { fixture, el } = await creer(vue(avec([])));
        await convocationsNonEnvoyees(fixture);
        bouton(el, exporterRt).click();
        const detail =
          'Le planning de RT ne contient aucune soutenance placée : le PDF serait vide. Retirez la ' +
          'publication pour placer des soutenances, puis publiez à nouveau.';
        http
          .expectOne('/api/plannings/50/pdf')
          .flush(new Blob([JSON.stringify({ status: 409, detail })]), {
            status: 409,
            statusText: 'Conflict',
          });
        await rafraichir(fixture);
        await rafraichir(fixture);
        expect(texte(el.querySelector('.alerte')!)).toBe(`Export en PDF impossible. ${detail}`);
        expect(focalise().getAttribute('data-pdf')).toBe('2');
      });
    });

    describe('retrait de la publication (US-79)', () => {
      const retirerRt = 'Retirer la publication du planning de RT';
      const motif = 'Président du jury malade le jour prévu';
      const retire: PlanningFiliere = {
        ...rtAvec,
        planning: { ...rtAvec.planning!, version: 5, retraits: 1 },
      };
      const retraitsRt = {
        filiereId: 2,
        retraits: [
          {
            id: 4,
            publiePar: 'Brahim Oumar',
            publieLe: '2026-12-27T21:05:00Z',
            retirePar: 'Brahim Oumar',
            retireLe: '2026-12-28T09:30:00Z',
            motif,
            avis: null,
          },
        ],
      };
      const confirmer = (rendu: ResultatRetirerDialog | undefined) =>
        vi
          .spyOn(TestBed.inject(MatDialog), 'open')
          .mockReturnValue({ afterClosed: () => of(rendu) } as never);

      it('propose « Retirer la publication » sur un planning publié, focus du dialogue sur « Annuler »', async () => {
        const { fixture, el } = await creer(vue(publie));
        await convocationsNonEnvoyees(fixture);
        const b = bouton(el, retirerRt);
        expect(b.getAttribute('data-retirer')).toBe('2');
        expect(texte(b)).toBe('edit Retirer la publication');
        const ouvrir = confirmer(undefined);
        b.click();
        expect(ouvrir.mock.calls[0][1]).toEqual(
          expect.objectContaining({ data: { planningId: 50, code: 'RT' }, autoFocus: '.annuler' }),
        );
        expect(http.match({ method: 'POST' })).toEqual([]);
        // Un brouillon ne propose pas de retrait.
        TestBed.resetTestingModule();
        const autre = await creer(vue(rtAvec));
        expect(autre.el.querySelector('button[data-retirer]')).toBeNull();
      });

      it('retire après le dialogue, montre l’historique et met le focus sur « Publier »', async () => {
        const { fixture, el } = await creer(vue(publie));
        await convocationsNonEnvoyees(fixture);
        confirmer({ version: 4, motif });
        const notification = vi.spyOn(TestBed.inject(MatSnackBar), 'open');
        const annonce = vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce');
        bouton(el, retirerRt).click();

        const req = http.expectOne({ method: 'POST', url: '/api/plannings/50/retrait' });
        expect(req.request.body).toEqual({ version: 4, motif });
        req.flush(retire);
        await rafraichir(fixture);
        http.expectOne('/api/plannings/retraits?filiereId=2').flush(retraitsRt);
        await rafraichir(fixture);

        const message = 'Publication du planning de RT retirée : il est de nouveau un brouillon.';
        expect(notification.mock.calls[0][0]).toBe(message);
        expect(annonce).toHaveBeenCalledWith(message);
        expect(focalise().getAttribute('data-publier')).toBe('2');
        expect(el.querySelector('button[data-retirer]')).toBeNull();
        expect(texte(el.querySelector('[data-retraits="2"]')!)).toContain(
          'Motif (interne) : ' + motif,
        );
      });

      it('affiche un refus et rend le focus à « Retirer la publication »', async () => {
        const { fixture, el } = await creer(vue(publie));
        await convocationsNonEnvoyees(fixture);
        confirmer({ version: 4, motif });
        bouton(el, retirerRt).click();
        const refus =
          "L'envoi des convocations de RT est en cours : attendez qu'il se termine pour retirer la publication.";
        http
          .expectOne({ method: 'POST', url: '/api/plannings/50/retrait' })
          .flush({ detail: refus }, { status: 409, statusText: 'Conflict' });
        await rafraichir(fixture);
        expect(texte(el.querySelector('section.bloc [role=alert]')!)).toBe(
          `Retrait refusé. ${refus}`,
        );
        expect(focalise().getAttribute('data-retirer')).toBe('2');
      });
    });
  });

  describe('textes des ajustements (US-76)', () => {
    const p = (champs: Partial<PlanningVue>): PlanningVue =>
      ({ ...rtAvec.planning!, ...champs }) as PlanningVue;

    it('accorde le signal « à régénérer » pour zéro, un et plusieurs membres hors liste', () => {
      expect(signalRegenerer(p({}))).toBeNull();
      expect(signalRegenerer(p({ aRegenerer: true }))).toBe(
        "La liste a changé depuis la génération ; aucun membre du brouillon n'en est sorti. " +
          'Générer à nouveau pourrait tenir compte des nouveaux jurés.',
      );
      expect(signalRegenerer(p({ horsListe: 1 }))).toBe(
        "1 membre du jury n'est plus dans la liste des jurés autorisés actifs : remplacez-le ou " +
          'générez à nouveau.',
      );
      expect(signalRegenerer(p({ horsListe: 3, aRegenerer: true }))).toBe(
        '3 membres du jury ne sont plus dans la liste des jurés autorisés actifs : remplacez-les ' +
          'ou générez à nouveau.',
      );
    });

    it('résume les ajustements par sorte', () => {
      expect(resumeAjustements(p({ ajustements: 2, deplacements: 2 }))).toBe(
        '2 déplacements faits à la main',
      );
      expect(resumeAjustements(p({ ajustements: 2, deplacements: 0 }))).toBe(
        '2 changements de jury faits à la main',
      );
      expect(resumeAjustements(p({ ajustements: 3, deplacements: 1 }))).toBe(
        '3 ajustements faits à la main (1 déplacement, 2 changements de jury)',
      );
      expect(resumeAjustements(p({ ajustements: 1, deplacements: 0, placements: 1 }))).toBe(
        '1 placement fait à la main',
      );
      expect(resumeAjustements(p({ ajustements: 4, deplacements: 1, placements: 2 }))).toBe(
        '4 ajustements faits à la main (1 déplacement, 2 placements, 1 changement de jury)',
      );
    });

    it('ne dit ni « mieux » ni « moins bien » quand une soutenance a été placée (US-77)', () => {
      const q = (total: number) => ({ equilibre: 0, trous: 0, specialite: 0, salles: 0, total });
      expect(ecartPenalites(q(5), q(7), true)).toEqual({
        affiche: 'Pénalités : total 5 → 7 (une soutenance de plus).',
        lu: 'Pénalités : total passé de 5 à 7, avec une soutenance de plus.',
      });
      expect(ecartPenalites(q(5), q(4), true)!.affiche).not.toContain('mieux');
    });
  });
});
