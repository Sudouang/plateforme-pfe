import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { Confirmation } from '../commun/confirmation';
import { AnnulerValidationDialog } from './annuler-validation-dialog';
import { PublierResultatsDialog } from './publier-resultats-dialog';
import { PageResultats } from './resultats';
import {
  AnneeLue,
  ResultatJure,
  Resultats,
  ResultatsFiliere,
  ResultatSoutenance,
} from './resultats.api';

registerLocaleData(localeFr);

const ADRESSE = '/api/filieres/resultats';

const ACTIVE: AnneeLue = { id: 2, libelle: '2026-2027', etat: 'ACTIVE' };
const PASSEE: AnneeLue = { id: 1, libelle: '2025-2026', etat: 'NON_ACTIVE' };

const jure = (surcharge: Partial<ResultatJure> = {}): ResultatJure => ({
  role: 'PRESIDENT',
  nom: 'Kaltouma Djibrine',
  vous: false,
  notesSaisies: 2,
  notes: null,
  moyenne: null,
  ...surcharge,
});

const soutenance = (surcharge: Partial<ResultatSoutenance> = {}): ResultatSoutenance => ({
  id: 7,
  projet: 'Annuaire LDAP',
  etudiants: ['Abdel Mahamat', 'Fatimé Ali'],
  date: '2027-06-14',
  heureDebut: '08:00:00',
  heureFin: '09:00:00',
  salle: 'Salle A',
  commencee: true,
  vousSiegez: false,
  notesSaisies: 3,
  notesAttendues: 4,
  noteFinale: null,
  jury: [jure(), jure({ role: 'RAPPORTEUR', nom: 'Mariam Moussa', notesSaisies: 1 })],
  versionNotes: 4,
  validation: null,
  annulations: [],
  quiValide: null,
  ...surcharge,
});

const filiere = (surcharge: Partial<ResultatsFiliere> = {}): ResultatsFiliere => ({
  filiereId: 1,
  code: 'RT',
  nom: 'Réseaux et télécommunications',
  publie: true,
  grille: true,
  nonPlacees: 0,
  criteres: [
    { id: 11, libelle: 'Rapport', ponderation: 60 },
    { id: 12, libelle: 'Oral', ponderation: 40 },
  ],
  soutenances: [soutenance()],
  ...surcharge,
});

describe('PageResultats', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<PageResultats>;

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
    fixture = TestBed.createComponent(PageResultats);
    fixture.detectChanges();
  });
  afterEach(() => http.verify());

  async function afficher(...filieres: ResultatsFiliere[]): Promise<void> {
    await repondre(ADRESSE, { annee: ACTIVE, annees: [ACTIVE, PASSEE], filieres });
  }

  async function repondre(adresse: string, reponse: Resultats): Promise<void> {
    http.expectOne(adresse).flush(reponse);
    fixture.detectChanges();
    await fixture.whenStable();
    // La liste des années n'affiche son choix qu'après coup.
    fixture.detectChanges();
  }

  /** L'année demandée par l'adresse, comme après un choix, un rechargement ou « Précédent ». */
  async function aller(annee: number | string | null): Promise<void> {
    await TestBed.inject(Router).navigate([], { queryParams: { annee } });
    fixture.detectChanges();
  }

  const racine = () => fixture.nativeElement as HTMLElement;
  const texte = (selecteur: string) =>
    (racine().querySelector(selecteur)?.textContent ?? '').replace(/\s+/g, ' ').trim();
  const cellules = (selecteur: string) =>
    Array.from(racine().querySelectorAll(selecteur), (e) =>
      (e.textContent ?? '').replace(/\s+/g, ' ').trim(),
    );

  it("nomme les jurés dont on attend les notes et n'affiche ni note finale ni détail", async () => {
    await afficher(filiere());

    expect(texte('.etat')).toContain('3 notes sur 4');
    expect(cellules('.attente li')).toEqual(['Mariam Moussa (Rapporteur) : 1 sur 2']);
    expect(racine().querySelector('details')).toBeNull();
    expect(texte('.soutenances')).not.toContain('Note finale');
    expect(texte('app-en-tete-carte')).toContain(
      '0 note finale sur 1 soutenance, 0 validée, 0 publiée',
    );
    expect(texte('.entete')).toContain("il n'y a pas de note finale");
  });

  it('affiche la note finale au centième et le détail par juré, moyennes non arrondies', async () => {
    await afficher(
      filiere({
        soutenances: [
          soutenance({
            notesSaisies: 4,
            noteFinale: 13.5,
            jury: [
              jure({ notes: [14.5, 0], moyenne: 8.7 }),
              jure({
                role: 'RAPPORTEUR',
                nom: 'Mariam Moussa',
                notes: [12.25, 13],
                moyenne: 12.555,
              }),
            ],
          }),
        ],
      }),
    );

    expect(texte('.finale')).toContain('Note finale : 13,50 / 20');
    expect(cellules('.notes thead th')).toEqual([
      'Critère',
      'Président Kaltouma Djibrine',
      'Rapporteur Mariam Moussa',
    ]);
    expect(cellules('.notes tbody td')).toEqual(['14,5', '12,25', '0', '13']);
    expect(cellules('.notes tfoot td')).toEqual(['8,7', '12,555']);
    expect(texte('summary')).toBe('Détail par juré pour Annuaire LDAP');
    expect(racine().querySelector('.attente')).toBeNull();
  });

  it('télécharge le procès-verbal, et seulement quand la note finale existe', async () => {
    const creer = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:pv');
    vi.spyOn(URL, 'revokeObjectURL').mockReturnValue();
    const clic = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockReturnValue();
    await afficher(
      filiere({ soutenances: [soutenance({ noteFinale: 13.69 }), soutenance({ id: 8 })] }),
    );
    const boutons = racine().querySelectorAll<HTMLButtonElement>('.proces-verbal');
    expect(boutons).toHaveLength(1);
    expect(texte('.proces-verbal')).toContain('Procès-verbal provisoire pour Annuaire LDAP');
    expect(texte('.decisions')).toContain('notes non validées');

    boutons[0].click();
    boutons[0].click();
    fixture.detectChanges();
    expect(texte('.proces-verbal')).toContain('Création du PDF…');
    http.expectOne('/api/soutenances/7/proces-verbal').flush(new Blob(['%PDF']));
    fixture.detectChanges();

    expect(creer).toHaveBeenCalledOnce();
    expect(clic).toHaveBeenCalledOnce();
    expect(texte('.proces-verbal')).toContain('Procès-verbal provisoire');
    vi.restoreAllMocks();
  });

  it('affiche le refus si une note a été effacée entre-temps, et retire l’ancienne note finale', async () => {
    await afficher(filiere({ soutenances: [soutenance({ noteFinale: 13.69 })] }));

    racine().querySelector<HTMLButtonElement>('.proces-verbal')!.click();
    http
      .expectOne('/api/soutenances/7/proces-verbal')
      .flush(new Blob([JSON.stringify({ detail: "Le procès-verbal n'est pas disponible." })]), {
        status: 409,
        statusText: 'Conflict',
      });
    await vi.waitFor(() => {
      fixture.detectChanges();
      expect(texte('.soutenances [role="alert"]')).toBe("Le procès-verbal n'est pas disponible.");
    });
    await afficher(filiere());
    expect(texte('.soutenances [role="alert"]')).toBe("Le procès-verbal n'est pas disponible.");
    expect(texte('.soutenances')).not.toContain('13,69');
    expect(racine().querySelector('.proces-verbal')).toBeNull();
  });

  it('explique au responsable qui siège pourquoi il ne voit que ses propres notes', async () => {
    await afficher(
      filiere({
        soutenances: [
          soutenance({
            vousSiegez: true,
            quiValide: 'Un administrateur doit la valider.',
            jury: [
              jure({ vous: true, notesSaisies: 1, notes: [10, null] }),
              jure({ role: 'RAPPORTEUR', nom: 'Mariam Moussa' }),
            ],
          }),
        ],
      }),
    );

    expect(texte('.info')).toContain('vous voyez seulement vos propres notes');
    expect(texte('.info')).toContain("masquées jusqu'à la publication des résultats");
    expect(texte('.info')).toContain('Un administrateur doit la valider.');
    expect(texte('summary')).toContain('Vos notes');
    expect(cellules('.notes thead th')).toEqual(['Critère', 'Président Kaltouma Djibrine']);
    expect(cellules('.notes tbody td')).toEqual(['10', 'Pas notée']);
    expect(cellules('.notes tfoot td')).toEqual(['Incomplète']);
  });

  it('dit quand la soutenance n’a pas commencé, sans accuser aucun juré', async () => {
    await afficher(
      filiere({ nonPlacees: 2, soutenances: [soutenance({ commencee: false, notesSaisies: 0 })] }),
    );

    expect(texte('.etat')).toContain('Pas encore commencée');
    expect(racine().querySelector('.attente')).toBeNull();
    expect(texte('.reste')).toContain('sans résultat : 2.');
  });

  it("explique l'absence de planning publié, de grille ou de soutenance", async () => {
    await afficher(
      filiere({ filiereId: 1, publie: false, grille: false, soutenances: [] }),
      filiere({ filiereId: 2, code: 'IG', grille: false, soutenances: [] }),
      filiere({ filiereId: 3, code: 'GL', soutenances: [] }),
    );

    const messages = cellules('app-etat-vide');
    expect(messages[0]).toContain("Le planning des soutenances de RT n'est pas publié");
    expect(messages[0]).toContain("pas non plus de grille d'évaluation");
    expect(messages[1]).toContain('le jury ne peut pas noter');
    expect(messages[2]).toContain('Aucune soutenance dans le planning de GL');
  });

  it('propose de réessayer après une erreur', async () => {
    http
      .expectOne(ADRESSE)
      .flush(
        { detail: "Aucune année universitaire n'est active." },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    expect(texte('.alerte')).toContain("Aucune année universitaire n'est active.");

    racine().querySelector<HTMLButtonElement>('.alerte button')!.click();
    await afficher(filiere());
    expect(racine().querySelector('.alerte')).toBeNull();
    expect(texte('h3')).toBe('Annuaire LDAP');
  });

  const VALIDEE = {
    noteFinale: 13.5,
    versionNotes: 4,
    validation: {
      id: 21,
      valideeLe: '2027-06-15T07:20:00Z',
      valideePar: 'Brahim Oumar',
      publieeLe: null,
      publieePar: null,
    },
  };

  it('valide après confirmation la note affichée, puis propose d’annuler', async () => {
    const demander = vi.spyOn(TestBed.inject(Confirmation), 'demander').mockReturnValue(of(true));
    document.body.append(racine());
    await afficher(filiere({ soutenances: [soutenance({ noteFinale: 13.5 })] }));
    expect(texte('.finale')).toContain('Pas encore validée');

    racine().querySelector<HTMLButtonElement>('.valider')!.click();
    expect(demander.mock.calls[0][0].message).toContain('note finale : 13,50 / 20');
    const envoi = http.expectOne('/api/soutenances/7/validation');
    expect(envoi.request.body).toEqual({ versionNotes: 4 });
    fixture.detectChanges();
    expect(texte('.valider')).toContain('Validation…');
    envoi.flush(soutenance(VALIDEE));
    fixture.detectChanges();
    await fixture.whenStable();

    expect(texte('.finale')).toContain('Validée le 15 juin 2027 à 08:20 par Brahim Oumar');
    expect(texte('.decisions')).toContain('PDF, notes validées');
    expect(texte('app-en-tete-carte')).toContain(
      '1 note finale sur 1 soutenance, 1 validée, 0 publiée',
    );
    expect(racine().querySelector('.valider')).toBeNull();
    expect(racine().querySelector('.annuler')).not.toBeNull();
    expect(document.activeElement?.id).toBe('etat-7');
    racine().remove();
  });

  it('ne valide rien sans confirmation', async () => {
    vi.spyOn(TestBed.inject(Confirmation), 'demander').mockReturnValue(of(false));
    await afficher(filiere({ soutenances: [soutenance({ noteFinale: 13.5 })] }));
    racine().querySelector<HTMLButtonElement>('.valider')!.click();
    http.expectNone('/api/soutenances/7/validation');
    expect(texte('.finale')).toContain('Pas encore validée');
  });

  it('montre la nouvelle note finale quand la validation est refusée', async () => {
    vi.spyOn(TestBed.inject(Confirmation), 'demander').mockReturnValue(of(true));
    await afficher(filiere({ soutenances: [soutenance({ noteFinale: 13.5 })] }));
    racine().querySelector<HTMLButtonElement>('.valider')!.click();
    http
      .expectOne('/api/soutenances/7/validation')
      .flush({ detail: 'Une note a changé.' }, { status: 409, statusText: 'Conflict' });
    await afficher(filiere({ soutenances: [soutenance({ noteFinale: 14.25, versionNotes: 5 })] }));

    expect(texte('.soutenances [role="alert"]')).toBe('Une note a changé.');
    expect(texte('.finale')).toContain('14,25');
    racine().querySelector<HTMLButtonElement>('.valider')!.click();
    expect(http.expectOne('/api/soutenances/7/validation').request.body).toEqual({
      versionNotes: 5,
    });
  });

  it('propose de réessayer si la page ne peut pas se mettre à jour après un refus', async () => {
    vi.spyOn(TestBed.inject(Confirmation), 'demander').mockReturnValue(of(true));
    await afficher(filiere({ soutenances: [soutenance({ noteFinale: 13.5 })] }));
    racine().querySelector<HTMLButtonElement>('.valider')!.click();
    http
      .expectOne('/api/soutenances/7/validation')
      .flush({ detail: 'Une note a changé.' }, { status: 409, statusText: 'Conflict' });
    http.expectOne(ADRESSE).error(new ProgressEvent('error'));
    fixture.detectChanges();
    expect(texte('.alerte button')).toBe('Réessayer');
  });

  it('annule la validation avec le motif saisi, puis montre l’historique', async () => {
    const ouvrir = vi
      .spyOn(TestBed.inject(MatDialog), 'open')
      .mockReturnValue({ afterClosed: () => of('Deux notes inversées') } as never);
    await afficher(filiere({ soutenances: [soutenance(VALIDEE)] }));
    racine().querySelector<HTMLButtonElement>('.annuler')!.click();
    expect(ouvrir.mock.calls[0][0]).toBe(AnnulerValidationDialog);
    const envoi = http.expectOne('/api/soutenances/7/validation/annulation');
    expect(envoi.request.body).toEqual({ validationId: 21, motif: 'Deux notes inversées' });
    const annulation = {
      noteFinale: 13.5,
      valideeLe: '2027-06-15T07:20:00Z',
      valideePar: 'Brahim Oumar',
      annuleeLe: '2027-06-15T08:00:00Z',
      annuleePar: 'Achta Abakar',
      motif: 'Deux notes inversées',
    };
    envoi.flush(
      soutenance({
        noteFinale: 13.5,
        annulations: [
          annulation,
          { ...annulation, annuleeLe: '2027-06-14T08:00:00Z', motif: null },
        ],
      }),
    );
    fixture.detectChanges();

    expect(texte('.finale')).toContain('Pas encore validée');
    expect(texte('.annulations summary')).toContain('2 validations annulées');
    const lignes = cellules('.annulations li');
    expect(lignes[0]).toBe(
      'Note finale 13,50 / 20, validée le 15 juin 2027 à 08:20 par Brahim Oumar, annulée le ' +
        '15 juin 2027 à 09:00 par Achta Abakar. Motif : Deux notes inversées',
    );
    expect(lignes[1]).toContain('Motif masqué, car vous faites partie de ce jury.');
  });

  it('ne laisse ni valider ni annuler une personne qui siège', async () => {
    await afficher(
      filiere({
        soutenances: [
          soutenance({ noteFinale: 13.5, vousSiegez: true }),
          soutenance({ id: 8, vousSiegez: true, ...VALIDEE }),
        ],
      }),
    );
    expect(racine().querySelector('.valider, .annuler')).toBeNull();
    expect(racine().querySelectorAll('.proces-verbal')).toHaveLength(2);
  });

  const PUBLIEE = {
    ...VALIDEE,
    validation: {
      ...VALIDEE.validation,
      publieeLe: '2027-06-16T09:00:00Z',
      publieePar: 'Brahim Oumar',
    },
  };

  /** Clique sur « Publier les résultats » ; le dialogue renvoie cette liste. */
  function publier(liste: string | undefined) {
    const ouvrir = vi
      .spyOn(TestBed.inject(MatDialog), 'open')
      .mockReturnValue({ afterClosed: () => of(liste) } as never);
    racine().querySelector<HTMLButtonElement>('.publier')!.click();
    return ouvrir;
  }

  it('publie la liste vue, relit la page et signale les comptes désactivés', async () => {
    document.body.append(racine());
    await afficher(filiere({ soutenances: [soutenance(VALIDEE)] }));
    expect(texte('.finale')).toContain('Pas encore publiée');
    const ouvrir = publier('v21');
    expect(ouvrir.mock.calls[0][0]).toBe(PublierResultatsDialog);
    expect(ouvrir.mock.calls[0][1]!.data).toEqual({ filiereId: 1, code: 'RT' });
    fixture.detectChanges();
    expect(texte('.publier')).toContain('Publication…');
    const envoi = http.expectOne('/api/filieres/1/publication-resultats');
    expect(envoi.request.body).toEqual({ liste: 'v21' });
    envoi.flush({ publies: 1, prevenus: 1, nonPrevenus: ['Fatimé Ali'] });
    await afficher(filiere({ soutenances: [soutenance(PUBLIEE)] }));

    expect(texte('.publication[role="status"] span')).toBe(
      '1 résultat publié. 1 étudiant prévenu par notification et par e-mail. ' +
        'Compte désactivé, à prévenir autrement : Fatimé Ali.',
    );
    expect(document.activeElement?.id).toBe('publication-1');
    expect(texte('.finale')).toContain('Publiée le 16 juin 2027 à 10:00 par Brahim Oumar');
    expect(texte('app-en-tete-carte')).toContain('1 validée, 1 publiée');
    // Une publication ne s'annule pas.
    expect(racine().querySelector('.annuler, .valider')).toBeNull();
    racine().remove();
  });

  it('explique le refus d’une liste dépassée, et ne publie rien si on renonce', async () => {
    await afficher(filiere({ soutenances: [soutenance(VALIDEE)] }));
    publier(undefined);
    http.expectNone('/api/filieres/1/publication-resultats');

    publier('v21');
    http
      .expectOne('/api/filieres/1/publication-resultats')
      .flush({ detail: 'La liste a changé.' }, { status: 409, statusText: 'Conflict' });
    await afficher(filiere({ soutenances: [soutenance({ noteFinale: 13.5 })] }));
    expect(texte('.publication[role="alert"] span')).toBe('La liste a changé.');
    expect(texte('.finale')).toContain('Pas encore validée');
  });

  it('ouvre le détail à celui qui siège après la publication', async () => {
    const jury = [
      jure({ vous: true, notes: [10, 12], moyenne: 10.8 }),
      jure({ role: 'RAPPORTEUR', nom: 'Mariam Moussa', notes: [14, 15], moyenne: 14.4 }),
    ];
    await afficher(filiere({ soutenances: [soutenance({ ...PUBLIEE, vousSiegez: true, jury })] }));
    expect(texte('.info')).toContain('vous voyez maintenant les notes de tous ses membres');
    expect(texte('summary')).toBe('Détail par juré pour Annuaire LDAP');
    expect(cellules('.notes tbody td')).toEqual(['10', '14', '12', '15']);
  });

  it('ne propose pas de publier sans planning publié ou sans grille', async () => {
    await afficher(
      filiere({ publie: false, soutenances: [] }),
      filiere({ filiereId: 2, grille: false, soutenances: [] }),
    );
    expect(racine().querySelector('.publier')).toBeNull();
  });

  const boutonsQuiModifient = '.publier, .valider, .annuler';

  it('choisit une année passée : lecture seule, dite en toutes lettres, et choix gardé dans l’adresse', async () => {
    await afficher(filiere({ soutenances: [soutenance({ noteFinale: 13.5 })] }));
    expect(racine().querySelectorAll(boutonsQuiModifient)).toHaveLength(2);
    expect(racine().querySelector('[data-lecture]')).toBeNull();
    expect(texte('mat-select')).toContain('2026-2027 (active)');

    racine().querySelector<HTMLElement>('.mat-mdc-select-trigger')!.click();
    fixture.detectChanges();
    const options = [...document.querySelectorAll<HTMLElement>('mat-option')];
    expect(options.map((o) => o.textContent?.trim())).toEqual([
      '2026-2027 (active)',
      '2025-2026 (non active)',
    ]);
    options[1].click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(TestBed.inject(Router).url).toBe('/?annee=1');
    // En attendant la réponse, rien de l'autre année ne reste affiché.
    expect(racine().querySelector('.soutenances')).toBeNull();

    await repondre(ADRESSE + '?anneeId=1', {
      annee: PASSEE,
      annees: [ACTIVE, PASSEE],
      filieres: [
        filiere({
          soutenances: [
            soutenance({ noteFinale: 13.5 }),
            soutenance({ ...VALIDEE, id: 8 }),
            soutenance({ id: 9 }),
          ],
        }),
      ],
    });
    expect(racine().querySelectorAll(boutonsQuiModifient)).toHaveLength(0);
    expect(racine().querySelectorAll('.proces-verbal')).toHaveLength(2);
    expect(texte('[data-lecture]')).toContain("L'année 2025-2026 n'est pas active");
    expect(texte('.soutenances')).toContain('Non validée');
    expect(texte('.soutenances')).toContain('Non publiée');
    expect(texte('.attente')).toContain('Notes manquantes de :');
    expect(texte('.entete')).not.toContain('Publier');
  });

  it('dit qu’une année est archivée et revient à l’année active avec l’adresse', async () => {
    await afficher(filiere());
    await aller(1);
    const archivee: AnneeLue = { ...PASSEE, etat: 'ARCHIVEE' };
    await repondre(ADRESSE + '?anneeId=1', {
      annee: archivee,
      annees: [ACTIVE, archivee],
      filieres: [
        filiere({ soutenances: [soutenance({ vousSiegez: true, noteFinale: 13.5 })] }),
        filiere({ filiereId: 2, publie: false, soutenances: [] }),
        filiere({ filiereId: 3, grille: false, soutenances: [] }),
      ],
    });
    expect(texte('[data-lecture]')).toContain('est archivée');
    expect(texte('.info')).toContain("car le résultat n'est pas publié");
    expect(cellules('app-etat-vide').join()).toContain("n'est pas publié pour cette année");
    expect(cellules('app-etat-vide').join()).toContain(
      "n'a pas de grille d'évaluation pour cette année.",
    );

    await aller(null);
    await afficher(filiere());
    expect(racine().querySelector('[data-lecture]')).toBeNull();
  });

  it('abandonne la lecture d’une année si une autre est choisie avant la réponse', async () => {
    await afficher(filiere());
    await aller(1);
    const lente = http.expectOne(ADRESSE + '?anneeId=1');
    await aller(null);
    expect(lente.cancelled).toBe(true);
    await afficher(filiere());
    expect(texte('mat-select')).toContain('2026-2027 (active)');
  });

  it('propose l’année active quand l’adresse demande une année introuvable, et ignore une adresse mal formée', async () => {
    await afficher(filiere());
    await aller(99);
    http
      .expectOne(ADRESSE + '?anneeId=99')
      .flush(
        { detail: 'Année universitaire introuvable.' },
        { status: 404, statusText: 'Absente' },
      );
    fixture.detectChanges();
    expect(texte('[role="alert"]')).toContain('Année universitaire introuvable.');
    racine().querySelector<HTMLButtonElement>('.retour')!.click();
    await fixture.whenStable();
    await afficher(filiere());
    expect(racine().querySelector('[role="alert"]')).toBeNull();

    await aller('abc');
    http.expectNone(() => true);
  });

  it('laisse choisir une année quand aucune n’est active', async () => {
    await repondre(ADRESSE, { annee: null, annees: [PASSEE], filieres: [] });
    expect(texte('app-etat-vide')).toContain("Aucune année universitaire n'est active.");
    expect(texte('app-etat-vide')).toContain('Choisissez une année');
    expect(racine().querySelector('mat-select')).not.toBeNull();
    expect(racine().textContent).not.toContain('Aucune filière active');
  });
});
