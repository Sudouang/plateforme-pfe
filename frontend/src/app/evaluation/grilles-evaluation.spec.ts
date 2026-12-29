import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { GrilleFiliere, Grilles } from './grille-evaluation.api';
import { phraseTotal } from './grille-filiere';
import { GrillesEvaluation } from './grilles-evaluation';

registerLocaleData(localeFr);

const URL = '/api/filieres/grilles-evaluation';
const URL_GL = '/api/filieres/1/grille-evaluation';

const gl: GrilleFiliere = {
  filiereId: 1,
  code: 'GL',
  nom: 'Génie logiciel',
  version: 3,
  criteres: [
    { id: 11, libelle: 'Rapport', ponderation: 60 },
    { id: 12, libelle: 'Oral', ponderation: 40 },
  ],
  modifieePar: 'Brahim Oumar',
  modifieeLe: '2026-03-02T09:00:00Z',
  bloquee: false,
};
const sansGrille: GrilleFiliere = {
  filiereId: 1,
  code: 'GL',
  nom: 'Génie logiciel',
  version: null,
  criteres: [],
  modifieePar: null,
  modifieeLe: null,
  bloquee: false,
};

describe('GrillesEvaluation', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<GrillesEvaluation>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => {
    http.verify();
    fixture.nativeElement.remove();
  });

  async function ouvrir(...filieres: GrilleFiliere[]): Promise<void> {
    fixture = TestBed.createComponent(GrillesEvaluation);
    // Dans le document : sinon aucun élément ne peut recevoir le focus.
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
    const grilles: Grilles = { annee: '2025-2026', filieres };
    http.expectOne(URL).flush(grilles);
    await rendre();
  }

  async function rendre(): Promise<void> {
    fixture.detectChanges();
    await fixture.whenStable();
  }

  const el = () => fixture.nativeElement as HTMLElement;
  const texte = (selecteur: string) =>
    el().querySelector(selecteur)?.textContent?.replace(/\s+/g, ' ').trim();
  const libelles = () => [...el().querySelectorAll<HTMLInputElement>('.libelle input')];
  const ponderations = () => [...el().querySelectorAll<HTMLInputElement>('.ponderation input')];

  function bouton(nom: string): HTMLButtonElement {
    const trouve = [...el().querySelectorAll('button')].find(
      (b) => (b.getAttribute('aria-label') ?? b.textContent ?? '').trim() === nom,
    );
    expect(trouve, nom).toBeDefined();
    return trouve as HTMLButtonElement;
  }

  async function cliquer(nom: string): Promise<void> {
    bouton(nom).click();
    await rendre();
  }

  async function saisir(champ: HTMLInputElement, valeur: string): Promise<void> {
    champ.value = valeur;
    champ.dispatchEvent(new Event('input'));
    await rendre();
  }

  it("affiche la grille enregistrée, son total et l'année", async () => {
    await ouvrir(gl);
    expect(texte('.entete')).toContain('Année 2025-2026');
    expect(libelles().map((c) => c.value)).toEqual(['Rapport', 'Oral']);
    expect(ponderations().map((c) => c.value)).toEqual(['60', '40']);
    expect(texte('.total')).toContain('Total : 100 % — le compte est bon');
    expect(texte('app-en-tete-carte')).toContain('enregistrée par Brahim Oumar, le 2 mars 2026');
    expect(el().textContent).not.toContain('Modifications non enregistrées');
  });

  it('explique une grille bloquée au lieu de laisser saisir puis refuser', async () => {
    await ouvrir({ ...gl, bloquee: true });
    expect(texte('[data-bloquee]')).toContain('Le jury a commencé à noter avec cette grille');
    expect(texte('ol')).toContain('Rapport 60 %');
    expect(el().querySelectorAll('input, button')).toHaveLength(0);
  });

  it('montre la grille bloquée après un refus : une note est arrivée pendant la saisie', async () => {
    await ouvrir(gl);
    await cliquer('Enregistrer la grille de GL');
    http.expectOne(URL_GL).flush({ detail: 'Noté.' }, { status: 409, statusText: 'Conflict' });
    await rendre();
    await cliquer('Recharger la grille de GL');
    http.expectOne(URL_GL).flush({ ...gl, bloquee: true });
    await rendre();
    expect(document.activeElement).toBe(el().querySelector('[data-bloquee]'));
  });

  it("explique qu'une filière n'a pas de grille, sans proposer de critère", async () => {
    await ouvrir(sansGrille);
    expect(texte('app-etat-vide')).toContain("Aucune grille d'évaluation pour cette filière");
    expect(libelles()).toHaveLength(0);
    expect(bouton('Enregistrer la grille de GL').disabled).toBe(false);
  });

  it('crée une grille et envoie les critères saisis, sans version', async () => {
    await ouvrir(sansGrille);
    await cliquer('Ajouter un critère à GL');
    expect(document.activeElement).toBe(libelles()[0]);
    await saisir(libelles()[0], ' Rapport ');
    await saisir(ponderations()[0], '100');
    await cliquer('Enregistrer la grille de GL');
    const requete = http.expectOne(URL_GL);
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({
      version: null,
      criteres: [{ id: null, libelle: 'Rapport', ponderation: 100 }],
    });
    requete.flush({ ...gl, criteres: [{ id: 20, libelle: 'Rapport', ponderation: 100 }] });
    await rendre();
    expect(el().textContent).not.toContain('Modifications non enregistrées');
    expect(document.body.textContent).toContain("Grille d'évaluation de GL enregistrée.");
  });

  it("écrit l'écart en toutes lettres et laisse « Enregistrer » utilisable", async () => {
    await ouvrir(gl);
    await saisir(ponderations()[0], '55');
    expect(texte('.total')).toContain('Total : 95 % — il manque 5 %');
    expect(el().textContent).toContain('Modifications non enregistrées');
    expect(bouton('Enregistrer la grille de GL').disabled).toBe(false);

    await cliquer('Enregistrer la grille de GL');
    http
      .expectOne(URL_GL)
      .flush({ detail: 'Il manque 5 %.' }, { status: 400, statusText: 'Bad Request' });
    await rendre();
    expect(texte('[role=alert]')).toBe('Il manque 5 %.');
    expect(document.activeElement).toBe(el().querySelector('[role=alert]'));
    // La saisie est conservée, pour être corrigée.
    expect(ponderations()[0].value).toBe('55');
  });

  it('envoie null pour une pondération vide ou illisible, que le serveur refusera', async () => {
    await ouvrir(gl);
    await saisir(ponderations()[0], '');
    await saisir(ponderations()[1], 'abc');
    expect(texte('.total')).toContain('Total : 0 % — il manque 100 %');
    await cliquer('Enregistrer la grille de GL');
    const requete = http.expectOne(URL_GL);
    expect(
      requete.request.body.criteres.map((c: { ponderation: unknown }) => c.ponderation),
    ).toEqual([null, null]);
    requete.flush({ detail: 'Refusé.' }, { status: 400, statusText: 'Bad Request' });
  });

  it("change l'ordre avec les boutons, garde les identifiants et le focus", async () => {
    await ouvrir(gl);
    await cliquer('Monter Oral');
    expect(libelles().map((c) => c.value)).toEqual(['Oral', 'Rapport']);
    expect(document.activeElement).toBe(bouton('Monter Oral'));
    // Déjà en tête : le bouton le dit et ne fait plus rien.
    expect(bouton('Monter Oral').getAttribute('aria-disabled')).toBe('true');
    await cliquer('Monter Oral');
    await cliquer('Descendre Rapport');
    expect(libelles().map((c) => c.value)).toEqual(['Oral', 'Rapport']);
    await cliquer('Enregistrer la grille de GL');
    const requete = http.expectOne(URL_GL);
    expect(requete.request.body).toEqual({
      version: 3,
      criteres: [
        { id: 12, libelle: 'Oral', ponderation: 40 },
        { id: 11, libelle: 'Rapport', ponderation: 60 },
      ],
    });
    requete.flush(gl);
  });

  it('retire un critère, place le focus à côté et permet d’annuler', async () => {
    await ouvrir(gl);
    await cliquer('Retirer Oral');
    expect(document.activeElement).toBe(libelles()[0]);
    await cliquer('Retirer Rapport');
    expect(document.activeElement).toBe(bouton('Ajouter un critère à GL'));
    expect(texte('app-etat-vide')).toContain('Aucun critère');
    await cliquer('Annuler les modifications de GL');
    expect(libelles().map((c) => c.value)).toEqual(['Rapport', 'Oral']);
  });

  it('propose de recharger la grille après un enregistrement simultané', async () => {
    await ouvrir(gl);
    await saisir(libelles()[0], 'Mémoire');
    await cliquer('Enregistrer la grille de GL');
    http
      .expectOne(URL_GL)
      .flush({ detail: 'Enregistrée par un autre.' }, { status: 409, statusText: 'Conflict' });
    await rendre();
    expect(texte('[role=alert]')).toContain('Enregistrée par un autre.');
    await cliquer('Recharger la grille de GL');
    http
      .expectOne(URL_GL)
      .flush({ ...gl, version: 4, criteres: [{ id: 11, libelle: 'Écrit', ponderation: 100 }] });
    await rendre();
    expect(libelles().map((c) => c.value)).toEqual(['Écrit']);
    expect(el().querySelector('[role=alert]')).toBeNull();
  });

  it('signale un rechargement impossible', async () => {
    await ouvrir(gl);
    await cliquer('Enregistrer la grille de GL');
    http.expectOne(URL_GL).flush({ detail: 'Conflit.' }, { status: 409, statusText: 'Conflict' });
    await rendre();
    await cliquer('Recharger la grille de GL');
    http.expectOne(URL_GL).flush(null, { status: 500, statusText: 'Erreur' });
    await rendre();
    expect(texte('[role=alert]')).toContain("L'opération a échoué.");
  });

  it('affiche une erreur de chargement et permet de réessayer', async () => {
    fixture = TestBed.createComponent(GrillesEvaluation);
    fixture.detectChanges();
    http
      .expectOne(URL)
      .flush({ detail: "Aucune année n'est active." }, { status: 409, statusText: 'Conflict' });
    await rendre();
    expect(texte('[role=alert]')).toContain("Aucune année n'est active.");
    await cliquer('Réessayer');
    http.expectOne(URL).flush({ annee: '2025-2026', filieres: [] });
    await rendre();
    expect(texte('app-etat-vide')).toContain('Aucune filière active.');
  });
});

describe('phraseTotal', () => {
  it('dit ce qui manque ou ce qui dépasse', () => {
    expect(phraseTotal(95)).toBe('Total : 95 % — il manque 5 %');
    expect(phraseTotal(105)).toBe('Total : 105 % — il y a 5 % de trop');
    expect(phraseTotal(100)).toBe('Total : 100 % — le compte est bon');
    expect(phraseTotal(99.5)).toBe('Total : 99,5 % — il manque 0,5 %');
  });
});
