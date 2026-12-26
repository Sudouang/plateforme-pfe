import { LiveAnnouncer } from '@angular/cdk/a11y';
import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { Confirmation } from '../commun/confirmation';
import { Session } from '../core/auth/auth.service';
import { JuresFiliere } from './jures.api';
import { Planning } from './planning';
import { NonPlaceeVue, PlanningFiliere, Plannings } from './planning.api';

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
        motif:
          'Aucun créneau de la période ne convient avec les données de la génération. Hawa Ahmat, ' +
          "l'encadrant, n'a déclaré aucune disponibilité couvrant un créneau de la période. " +
          'Sur 40 créneaux : encadrant indisponible sur 40.',
        cause: 'ENCADRANT_INDISPONIBLE',
        blocagePrincipal: 'ENCADRANT_INDISPONIBLE',
        repartition: [{ blocage: 'ENCADRANT_INDISPONIBLE', creneaux: 40 }],
        vousEtesEncadrant: false,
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

  /** Sans attendre la stabilité : utilisable avec de faux minuteurs. */
  function creerTout(v: Plannings) {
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
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  async function creer(v: Plannings) {
    const cree = creerTout(v);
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
      'La liste des jurés autorisés a changé depuis la génération',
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
    expect(bloc.querySelector('.rappel')!.textContent).toContain('générez à nouveau le brouillon');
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
});
