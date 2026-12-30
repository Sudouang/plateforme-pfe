import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { Confirmation } from '../commun/confirmation';
import { ReprendreDialog } from './reprendre-dialog';
import { Reprises } from './reprises';
import { AnterieurDialog, anneesPassees } from './anterieur-dialog';
import { Candidats, DejaSoutenu, PreparationReprise, Reprises as Liste } from './reprises.api';

registerLocaleData(localeFr);

const vide: Liste = {
  annee: '2026-2027',
  aReprendre: [],
  repris: [],
  dejaSoutenus: [],
  filieres: [],
};
const liste: Liste = {
  annee: '2026-2027',
  aReprendre: [
    {
      projetId: 4,
      filiere: 'RT',
      annee: '2025-2026',
      titre: 'Capteurs',
      encadrant: 'Idriss Saleh',
      encadrantParti: true,
      etudiants: ['Abdel Mahamat', 'Fatimé Ali'],
      refus: null,
    },
    {
      projetId: 5,
      filiere: 'RT',
      annee: '2025-2026',
      titre: 'Paie',
      encadrant: 'Kaltouma Djibrine',
      encadrantParti: false,
      etudiants: ['Hawa Ahmat'],
      refus: 'Des notes ont été données à ce projet.',
    },
  ],
  repris: [
    {
      projetId: 9,
      filiere: 'RT',
      titre: 'Stock',
      encadrant: 'Kaltouma Djibrine',
      auteurOrigine: 'Idriss Saleh',
      etudiants: ['Moussa Hassan'],
      anneeOrigine: '2025-2026',
      anterieur: false,
      reprisLe: '2026-11-03T09:00:00Z',
      reprisPar: 'Brahim Oumar',
      nonAnnulable: null,
    },
    {
      projetId: 10,
      filiere: 'RT',
      titre: 'Annuaire',
      encadrant: 'Kaltouma Djibrine',
      auteurOrigine: null,
      etudiants: ['Zara Djibrine'],
      anneeOrigine: '2025-2026',
      anterieur: false,
      reprisLe: '2026-11-02T09:00:00Z',
      reprisPar: 'Brahim Oumar',
      nonAnnulable: "Un livrable est déjà déposé : la reprise ne s'annule plus.",
    },
  ],
  dejaSoutenus: [],
  filieres: [{ id: 3, code: 'RT', nom: 'Réseaux et télécommunications' }],
};

const soutenu = (etudiantId: number, nom: string): DejaSoutenu => ({
  etudiantId,
  nom,
  matricule: `RT-${etudiantId}`,
  filiere: 'RT',
  annee: '2025-2026',
  titre: 'Capteurs',
  dansLesListes: false,
  nonAnnulable: null,
  refus: null,
});

const texteDe = (f: ComponentFixture<unknown>) =>
  ((f.nativeElement as HTMLElement).textContent ?? '').replace(/\s+/g, ' ');
const bouton = (f: ComponentFixture<unknown>, texte: string) =>
  [...(f.nativeElement as HTMLElement).querySelectorAll('button')].find((b) =>
    b.textContent!.includes(texte),
  )!;

describe('Reprises (US-80)', () => {
  let http: HttpTestingController;
  const confirmation = { demander: vi.fn() };
  const dialogue = { open: vi.fn() };

  beforeEach(() => {
    vi.clearAllMocks();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: Confirmation, useValue: confirmation },
        { provide: MatDialog, useValue: dialogue },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  function ouvrir(l: Liste) {
    const f = TestBed.createComponent(Reprises);
    f.detectChanges();
    http.expectOne('/api/reprises').flush(l);
    f.detectChanges();
    return f;
  }

  it('montre les projets à reprendre, la raison d’un refus et les projets repris', () => {
    const f = ouvrir(liste);
    const t = texteDe(f);
    expect(t).toContain('Année 2026-2027.');
    expect(t).toContain('À remplacer');
    expect(t).toContain("Impossible pour l'instant");
    expect(t).toContain('Des notes ont été données à ce projet.');
    expect(t).toContain('le 3 novembre 2026');
    expect(t).toContain("Sujet proposé à l'origine par Idriss Saleh");
    expect(t).toContain('Un livrable est déjà déposé');
    const el = f.nativeElement as HTMLElement;
    expect(el.querySelectorAll('[aria-label^="Reprendre «"]')).toHaveLength(1);
    expect(el.querySelectorAll('[aria-label^="Annuler la reprise"]')).toHaveLength(1);
  });

  it('dit quand il n’y a rien, et permet de recharger après une erreur', () => {
    expect(texteDe(ouvrir(vide))).toContain(
      "Aucun projet des années passées n'attend d'être repris.",
    );
    const f = TestBed.createComponent(Reprises);
    f.detectChanges();
    http
      .expectOne('/api/reprises')
      .flush({ detail: 'Aucune année active.' }, { status: 409, statusText: 'Conflict' });
    f.detectChanges();
    expect(texteDe(f)).toContain('Aucune année active.');
    bouton(f, 'Recharger').click();
    http.expectOne('/api/reprises').flush(vide);
  });

  it('ouvre le dialogue puis affiche la nouvelle liste', () => {
    const f = ouvrir(liste);
    dialogue.open.mockReturnValueOnce({ afterClosed: () => of(undefined) });
    bouton(f, 'Reprendre').click();
    f.detectChanges();
    expect(dialogue.open.mock.calls[0][1].data).toBe(4);
    expect(texteDe(f)).toContain('Capteurs');
    dialogue.open.mockReturnValueOnce({ afterClosed: () => of(vide) });
    // La notification s'ouvre dans la page : le faux MatDialog ne la gêne pas.
    bouton(f, 'Reprendre').click();
    f.detectChanges();
    expect(texteDe(f)).not.toContain('Capteurs');
  });

  it('annule une reprise après confirmation, et montre un refus', () => {
    const f = ouvrir(liste);
    confirmation.demander.mockReturnValueOnce(of(false));
    bouton(f, 'Annuler la reprise').click();
    confirmation.demander.mockReturnValue(of(true));
    bouton(f, 'Annuler la reprise').click();
    expect(confirmation.demander.mock.calls[0][0].message).toContain('ne reviennent pas');
    http
      .expectOne({ method: 'DELETE', url: '/api/reprises/9' })
      .flush(
        { detail: 'Une réunion est déjà consignée.' },
        { status: 409, statusText: 'Conflict' },
      );
    f.detectChanges();
    expect(texteDe(f)).toContain('Une réunion est déjà consignée.');
    bouton(f, 'Annuler la reprise').click();
    http.expectOne({ method: 'DELETE', url: '/api/reprises/9' }).flush(vide);
    f.detectChanges();
    expect(texteDe(f)).toContain('Aucun projet repris en 2026-2027.');
  });

  it('ajoute un projet d’avant la plateforme et adapte le message de son annulation', () => {
    const f = ouvrir({ ...liste, repris: [{ ...liste.repris[0], anterieur: true }] });
    expect(texteDe(f)).toContain('projet de 2025-2026, commencé avant la plateforme');
    confirmation.demander.mockReturnValueOnce(of(false));
    bouton(f, 'Annuler la reprise').click();
    expect(confirmation.demander.mock.calls[0][0].message).toContain(
      'remplir de nouveau le formulaire',
    );
    dialogue.open.mockReturnValueOnce({ afterClosed: () => of(undefined) });
    bouton(f, "Ajouter un projet d'avant").click();
    expect(dialogue.open.mock.calls[0][1].data).toEqual(liste.filieres);
    dialogue.open.mockReturnValueOnce({ afterClosed: () => of(vide) });
    bouton(f, "Ajouter un projet d'avant").click();
    f.detectChanges();
    expect(texteDe(f)).toContain('Aucun projet repris en 2026-2027.');
    expect(bouton(f, "Ajouter un projet d'avant")).toBeUndefined();
  });

  it('réinscrit un étudiant qui a déjà soutenu, puis annule', () => {
    const f = ouvrir({ ...vide, dejaSoutenus: [soutenu(1, 'Abdel Mahamat')] });
    confirmation.demander.mockReturnValueOnce(of(false));
    bouton(f, 'Réinscrire cette année').click();
    confirmation.demander.mockReturnValue(of(true));
    bouton(f, 'Réinscrire cette année').click();
    const reinscrit = { ...soutenu(1, 'Abdel Mahamat'), dansLesListes: true };
    http
      .expectOne({ method: 'POST', url: '/api/reprises/reinscriptions/1' })
      .flush({ ...vide, dejaSoutenus: [reinscrit] });
    f.detectChanges();
    expect(texteDe(f)).toContain("Dans les listes de l'année");

    confirmation.demander.mockReturnValueOnce(of(false));
    bouton(f, 'Annuler la réinscription').click();
    bouton(f, 'Annuler la réinscription').click();
    http
      .expectOne({ method: 'DELETE', url: '/api/reprises/reinscriptions/1' })
      .flush({ detail: 'Des vœux sont déjà classés.' }, { status: 409, statusText: 'Conflict' });
    f.detectChanges();
    expect(texteDe(f)).toContain('Des vœux sont déjà classés.');
  });

  it('cherche parmi les étudiants qui ont soutenu, les réinscrits d’abord', () => {
    const beaucoup = Array.from({ length: 11 }, (_, i) => soutenu(i + 1, `Étudiant ${i + 1}`));
    const f = ouvrir({
      ...vide,
      dejaSoutenus: [
        ...beaucoup,
        { ...soutenu(20, 'Fatimé Ali'), dansLesListes: true, nonAnnulable: 'Binôme formé.' },
        { ...soutenu(21, 'Hawa Ahmat'), refus: 'Compte désactivé.' },
      ],
    });
    const lignes = () =>
      [...(f.nativeElement as HTMLElement).querySelectorAll('tbody tr')].map((l) => l.textContent!);
    expect(lignes()).toHaveLength(10);
    expect(lignes()[0]).toContain('Fatimé Ali');
    expect(lignes()[0]).toContain('Binôme formé.');
    expect(texteDe(f)).toContain('10 étudiants affichés sur 13');
    const champ = (f.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      'input[type=search]',
    )!;
    const chercher = (texte: string) => {
      champ.value = texte;
      champ.dispatchEvent(new Event('input'));
      f.detectChanges();
    };
    chercher('hawa');
    expect(lignes()).toHaveLength(1);
    expect(lignes()[0]).toContain('Compte désactivé.');
    chercher('personne');
    expect(texteDe(f)).toContain('Aucun étudiant ne correspond.');
  });
});

describe('ReprendreDialog (US-80)', () => {
  let http: HttpTestingController;
  const fermer = vi.fn();
  const perte = { code: 'PERTES:1:2::0', texte: 'Abdel Mahamat perdra ses 2 vœux.' };
  const depassement = { code: 'CAPACITE:7:5', texte: 'Kaltouma Djibrine encadre déjà 5 projets.' };

  const preparation: PreparationReprise = {
    projetId: 4,
    filiere: 'RT',
    annee: '2025-2026',
    anneeActive: '2026-2027',
    titre: 'Capteurs',
    encadrant: 'Idriss Saleh',
    encadrantParti: false,
    auteurOrigine: null,
    refus: null,
    ensemble: false,
    membres: [
      { id: 1, nom: 'Abdel Mahamat', matricule: 'RT-001', refus: null, confirmation: perte },
      { id: 2, nom: 'Fatimé Ali', matricule: 'RT-002', refus: null, confirmation: null },
    ],
    confirmations: [],
    encadrants: [
      {
        id: 6,
        nom: 'Idriss Saleh',
        entreprise: null,
        capacite: 5,
        encadres: 1,
        confirmation: null,
      },
    ],
    planning: 'Le brouillon du planning de RT ne contient pas ce projet.',
  };

  beforeEach(() => {
    fermer.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MAT_DIALOG_DATA, useValue: 4 },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  function ouvrir(p: PreparationReprise) {
    const f = TestBed.createComponent(ReprendreDialog);
    f.detectChanges();
    http.expectOne('/api/reprises/4').flush(p);
    f.detectChanges();
    return f;
  }
  const cases = (f: ComponentFixture<unknown>) =>
    (f.nativeElement as HTMLElement).querySelectorAll<HTMLInputElement>('input[type=checkbox]');
  function cliquer(f: ComponentFixture<unknown>, i: number) {
    cases(f)[i].click();
    f.detectChanges();
  }

  it('annonce l’effet sur le planning et exige de confirmer ce qui sera perdu', () => {
    const f = ouvrir(preparation);
    expect(texteDe(f)).toContain('Le brouillon du planning de RT');
    expect(texteDe(f)).toContain('Idriss Saleh – 1 projet sur 5 cette année');
    expect(texteDe(f)).toContain('perdra ses 2 vœux');
    expect(bouton(f, 'Reprendre le projet').disabled).toBe(true);
    cliquer(f, 2);
    expect(bouton(f, 'Reprendre le projet').disabled).toBe(false);

    // Sans Abdel, plus rien à confirmer ; s'il revient, la confirmation vaut encore pour le même point.
    cliquer(f, 0);
    expect(cases(f)).toHaveLength(2);
    expect(bouton(f, 'Reprendre le projet').disabled).toBe(false);
    cliquer(f, 1);
    expect(bouton(f, 'Reprendre le projet').disabled).toBe(true);
    cliquer(f, 0);

    bouton(f, 'Reprendre le projet').click();
    const requete = http.expectOne({ method: 'POST', url: '/api/reprises/4' });
    expect(requete.request.body).toEqual({
      etudiants: [1],
      encadrantId: null,
      confirmations: [perte.code],
    });
    requete.flush(vide);
    expect(fermer).toHaveBeenCalledWith(vide);
  });

  it('fait choisir un remplaçant quand l’encadrant est parti', () => {
    const f = ouvrir({
      ...preparation,
      encadrantParti: true,
      auteurOrigine: 'Hawa Ahmat',
      membres: [preparation.membres[1]],
      encadrants: [
        {
          id: 7,
          nom: 'Kaltouma Djibrine',
          entreprise: null,
          capacite: 5,
          encadres: 5,
          confirmation: depassement,
        },
        {
          id: 8,
          nom: 'Nour Hissein',
          entreprise: 'Banque du Ouaddaï',
          capacite: null,
          encadres: 0,
          confirmation: null,
        },
      ],
    });
    expect(texteDe(f)).toContain("Idriss Saleh n'encadre plus de projets");
    expect(texteDe(f)).toContain("à l'origine par Hawa Ahmat");
    expect(bouton(f, 'Reprendre le projet').disabled).toBe(true);
    const page = f.componentInstance;
    page['encadrantId'].set(7);
    f.detectChanges();
    expect(texteDe(f)).toContain('encadre déjà 5 projets');
    cliquer(f, 1);
    expect(bouton(f, 'Reprendre le projet').disabled).toBe(false);
    page['encadrantId'].set(8);
    f.detectChanges();
    expect(page['libelle'](page['encadrant']()!)).toBe(
      'Nour Hissein (Banque du Ouaddaï) – 0 projet',
    );
    bouton(f, 'Reprendre le projet').click();
    const requete = http.expectOne({ method: 'POST', url: '/api/reprises/4' });
    expect(requete.request.body).toEqual({ etudiants: [2], encadrantId: 8, confirmations: [] });
    requete.flush(vide);
  });

  it('relit la situation après un refus et redemande la confirmation', () => {
    const f = ouvrir(preparation);
    cliquer(f, 2);
    bouton(f, 'Reprendre le projet').click();
    http
      .expectOne({ method: 'POST', url: '/api/reprises/4' })
      .flush({ detail: 'À confirmer : 3 vœux.' }, { status: 409, statusText: 'Conflict' });
    const change = { code: 'PERTES:1:3::0', texte: 'Abdel Mahamat perdra ses 3 vœux.' };
    http.expectOne('/api/reprises/4').flush({
      ...preparation,
      membres: [
        { ...preparation.membres[0], confirmation: change },
        { ...preparation.membres[1], refus: 'Fatimé Ali a déjà un projet cette année.' },
      ],
    });
    f.detectChanges();
    expect(texteDe(f)).toContain('À confirmer : 3 vœux.');
    expect(texteDe(f)).toContain('perdra ses 3 vœux');
    expect(cases(f)[1].disabled).toBe(true);
    expect(cases(f)[2].checked).toBe(false);
    expect(bouton(f, 'Reprendre le projet').disabled).toBe(true);
  });

  it('coche ou décoche ensemble deux étudiants déjà en binôme', () => {
    const binome = {
      ...preparation,
      ensemble: true,
      membres: preparation.membres.map((m) => ({ ...m, confirmation: null })),
      confirmations: [{ code: 'BINOME:8:0', texte: 'Le binôme formé cette année sera remplacé.' }],
    };
    const f = ouvrir(binome);
    expect(texteDe(f)).toContain('ils reprennent leur projet ensemble');
    cliquer(f, 0);
    expect([cases(f)[0].checked, cases(f)[1].checked]).toEqual([false, false]);
    cliquer(f, 1);
    expect([cases(f)[0].checked, cases(f)[1].checked]).toEqual([true, true]);
    cliquer(f, 2);
    bouton(f, 'Reprendre le projet').click();
    const requete = http.expectOne({ method: 'POST', url: '/api/reprises/4' });
    expect(requete.request.body.etudiants).toEqual([1, 2]);
    expect(requete.request.body.confirmations).toEqual(['BINOME:8:0']);
    requete.flush({ detail: 'Refus.' }, { status: 409, statusText: 'Conflict' });
    // L'un des deux ne peut plus : l'autre n'est pas repris seul.
    http.expectOne('/api/reprises/4').flush({
      ...binome,
      membres: [binome.membres[0], { ...binome.membres[1], refus: 'Compte désactivé.' }],
    });
    f.detectChanges();
    expect(bouton(f, 'Reprendre le projet').disabled).toBe(true);
  });

  it('ne propose rien quand le projet est refusé ou introuvable', () => {
    const f = ouvrir({ ...preparation, refus: 'Les résultats de ce projet sont publiés.' });
    expect(texteDe(f)).toContain('Les résultats de ce projet sont publiés.');
    expect(bouton(f, 'Reprendre le projet')).toBeUndefined();
    expect(bouton(f, 'Fermer')).toBeDefined();
    const g = TestBed.createComponent(ReprendreDialog);
    g.detectChanges();
    http
      .expectOne('/api/reprises/4')
      .flush({ detail: 'Projet introuvable.' }, { status: 404, statusText: 'Not Found' });
    g.detectChanges();
    expect(texteDe(g)).toContain('Projet introuvable.');
  });
});

describe('AnterieurDialog (US-80)', () => {
  let http: HttpTestingController;
  const fermer = vi.fn();
  const perte = { code: 'PERTES:1:2::0', texte: 'Hawa Ahmat perdra ses 2 vœux.' };
  const candidats: Candidats = {
    filiereId: 3,
    filiere: 'RT',
    anneeActive: '2026-2027',
    etudiants: [
      { id: 1, nom: 'Hawa Ahmat', matricule: 'RT-1', refus: null, confirmation: perte },
      { id: 2, nom: 'Moussa Hassan', matricule: 'RT-2', refus: null, confirmation: null },
    ],
    encadrants: [
      {
        id: 7,
        nom: 'Kaltouma Djibrine',
        entreprise: null,
        capacite: 5,
        encadres: 5,
        confirmation: { code: 'CAPACITE:7:5', texte: 'Kaltouma Djibrine encadre déjà 5 projets.' },
      },
    ],
    planning: null,
  };

  beforeEach(() => {
    fermer.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: MAT_DIALOG_DATA,
          useValue: [
            { id: 3, code: 'RT', nom: 'Réseaux' },
            { id: 4, code: 'IG', nom: 'Gestion' },
          ],
        },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  function ouvrir() {
    const f = TestBed.createComponent(AnterieurDialog);
    f.detectChanges();
    http.expectOne('/api/reprises/anterieurs/3').flush(candidats);
    f.detectChanges();
    return f;
  }
  const saisie = {
    etudiant: 1,
    second: 2,
    annee: '2023-2024',
    titre: 'Annuaire',
    domaine: 'Web',
    description: 'Un annuaire.',
    encadrantId: 7,
  };
  function confirmer(f: ComponentFixture<unknown>) {
    (f.nativeElement as HTMLElement)
      .querySelector<HTMLInputElement>('input[type=checkbox]')!
      .click();
    f.detectChanges();
  }

  it('propose les dix années d’avant', () => {
    expect(anneesPassees('2026-2027').slice(0, 2)).toEqual(['2025-2026', '2024-2025']);
    expect(anneesPassees('2026-2027')).toHaveLength(10);
  });

  it('signale les champs vides, puis envoie le projet une fois les points confirmés', () => {
    const f = ouvrir();
    bouton(f, 'Ajouter le projet').click();
    f.detectChanges();
    expect(texteDe(f)).toContain('Choisissez un étudiant.');
    expect(texteDe(f)).toContain('Saisissez le titre.');
    expect(texteDe(f)).toContain("Choisissez l'année.");

    f.componentInstance['formulaire'].setValue(saisie);
    f.detectChanges();
    expect(texteDe(f)).toContain('perdra ses 2 vœux');
    expect(texteDe(f)).toContain('encadre déjà 5 projets');
    expect(bouton(f, 'Ajouter le projet').disabled).toBe(true);
    f.componentInstance['ajouter']();
    confirmer(f);
    bouton(f, 'Ajouter le projet').click();
    const requete = http.expectOne({ method: 'POST', url: '/api/reprises/anterieurs/3' });
    expect(requete.request.body).toEqual({
      etudiants: [1, 2],
      titre: 'Annuaire',
      domaine: 'Web',
      description: 'Un annuaire.',
      encadrantId: 7,
      annee: '2023-2024',
      confirmations: [perte.code, 'CAPACITE:7:5'],
    });
    requete.flush(vide);
    expect(fermer).toHaveBeenCalledWith(vide);
  });

  it('garde la saisie après un refus et redemande la confirmation', () => {
    const f = ouvrir();
    f.componentInstance['formulaire'].setValue(saisie);
    f.detectChanges();
    confirmer(f);
    bouton(f, 'Ajouter le projet').click();
    http
      .expectOne({ method: 'POST', url: '/api/reprises/anterieurs/3' })
      .flush(
        { detail: 'Moussa Hassan a déjà un projet cette année.' },
        { status: 409, statusText: 'Conflict' },
      );
    http
      .expectOne('/api/reprises/anterieurs/3')
      .flush({ ...candidats, etudiants: [candidats.etudiants[0]] });
    f.detectChanges();
    expect(texteDe(f)).toContain('a déjà un projet cette année');
    expect(f.componentInstance['formulaire'].getRawValue()).toEqual({ ...saisie, second: 0 });
    expect(bouton(f, 'Ajouter le projet').disabled).toBe(true);
  });

  it('change de filière sans mélanger les réponses, et le dit quand personne ne convient', () => {
    const f = TestBed.createComponent(AnterieurDialog);
    f.detectChanges();
    const premiere = http.expectOne('/api/reprises/anterieurs/3');
    f.componentInstance['changerFiliere'](4);
    http
      .expectOne('/api/reprises/anterieurs/4')
      .flush({ ...candidats, filiereId: 4, filiere: 'IG', etudiants: [] });
    premiere.flush(candidats);
    f.detectChanges();
    expect(texteDe(f)).toContain('Aucun étudiant de IG ne peut continuer un tel projet');
    expect(bouton(f, 'Ajouter le projet')).toBeUndefined();
    f.componentInstance['changerFiliere'](3);
    http
      .expectOne('/api/reprises/anterieurs/3')
      .flush({ detail: 'Filière introuvable.' }, { status: 404, statusText: 'Not Found' });
    f.detectChanges();
    expect(texteDe(f)).toContain('Filière introuvable.');
  });
});
