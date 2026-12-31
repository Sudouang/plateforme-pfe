import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatChipInputEvent } from '@angular/material/chips';
import { provideRouter, Router } from '@angular/router';
import { AnneeActive } from '../core/annee/annee-active.service';
import { FormGroup } from '@angular/forms';
import { Catalogue, DELAI_RECHERCHE_MS } from './catalogue';
import { FicheSujet } from './fiche-sujet';
import { MesSujets } from './mes-sujets';
import { MAX_TECHNOLOGIES, ProposerSujet } from './proposer-sujet';
import { SujetsAValider } from './sujets-a-valider';
import {
  Catalogue as ReponseCatalogue,
  Comparaison,
  FiliereOption,
  Sujet,
  SujetAValider,
  SujetResume,
} from './sujets.api';
import { Confirmation } from '../commun/confirmation';
import { of } from 'rxjs';

registerLocaleData(localeFr);

const filieres: FiliereOption[] = [
  {
    id: 1,
    code: 'GL',
    nom: 'Génie logiciel',
    niveau: 'LICENCE',
    departementNom: 'Génie informatique',
  },
  {
    id: 2,
    code: 'RT',
    nom: 'Réseaux et télécommunications',
    niveau: 'LICENCE',
    departementNom: 'Génie informatique',
  },
  {
    id: 3,
    code: 'ER',
    nom: 'Énergies renouvelables',
    niveau: 'LICENCE',
    departementNom: 'Génie électrique',
  },
];

const resume: SujetResume = {
  id: 7,
  titre: 'Plateforme de gestion des PFE',
  domaine: 'Génie logiciel',
  nbEtudiants: 2,
  statut: 'BROUILLON',
  annee: '2025-2026',
  filieres: [{ id: 1, code: 'GL', nom: 'Génie logiciel' }],
  dateModification: '2026-01-15T10:00:00Z',
};

const sujet: Sujet = {
  ...resume,
  description: 'Une description',
  objectifs: 'Des objectifs',
  prerequis: null,
  technologies: ['Angular', 'Spring Boot'],
  motifRefus: null,
  auteur: { id: 3, nom: 'Brahim', prenom: 'Ousmane' },
  entreprise: null,
  dateCreation: '2026-01-15T10:00:00Z',
  dateSoumission: null,
  decideur: null,
  dateDecision: null,
  modifiable: true,
  soumettable: true,
  decidable: false,
  raisonVerrou: null,
};

/** Le même sujet, soumis, vu par le responsable de la filière GL (US-16). */
const soumis: Sujet = {
  ...sujet,
  statut: 'SOUMIS',
  dateSoumission: '2026-01-16T09:00:00Z',
  modifiable: false,
  soumettable: false,
  decidable: true,
};

const RAISON = "L'année 2025-2026 n'est pas active : ses sujets ne se modifient pas.";

/** Ouvre une session dans le navigateur avant que le service d'authentification la lise. */
function connecter(id: number, role: 'ENSEIGNANT' | 'RESPONSABLE') {
  sessionStorage.setItem(
    'pfe.session',
    JSON.stringify({
      jeton: 'j',
      expiration: '2999-01-01T00:00:00Z',
      utilisateur: { id, nom: 'N', prenom: 'P', email: 'p@insta.td', role },
    }),
  );
}

function bouton(el: HTMLElement, libelle: string): HTMLButtonElement | undefined {
  return [...el.querySelectorAll('button')].find((b) => b.textContent!.includes(libelle));
}

function configurer() {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: LOCALE_ID, useValue: 'fr' },
    ],
  });
  return TestBed.inject(HttpTestingController);
}

function saisir(el: HTMLElement, selecteur: string, valeur: string) {
  const champ = el.querySelector<HTMLInputElement | HTMLTextAreaElement>(selecteur)!;
  champ.value = valeur;
  champ.dispatchEvent(new Event('input'));
}

function jeton(valeur: string): MatChipInputEvent {
  return { value: valeur, chipInput: { clear: vi.fn() } } as unknown as MatChipInputEvent;
}

describe('MesSujets', () => {
  let http: HttpTestingController;

  beforeEach(() => (http = configurer()));
  afterEach(() => http.verify());

  it('liste les sujets avec leur statut et un lien vers leur fiche', async () => {
    const fixture = TestBed.createComponent(MesSujets);
    fixture.detectChanges();
    http
      .expectOne('/api/sujets/mes-sujets')
      .flush([resume, { ...resume, id: 8, reprisDe: '2024-2025' }]);
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const ligne = el.querySelector('tbody tr')!;
    expect(ligne.textContent).toContain('Brouillon');
    expect(ligne.textContent).toContain('Binôme');
    expect(ligne.textContent).toContain('GL');
    expect(ligne.querySelector('a')!.getAttribute('href')).toBe('/sujets/7');
    expect(ligne.textContent).not.toContain('Projet repris');
    expect(el.querySelectorAll('tbody tr')[1].textContent).toContain('Projet repris de 2024-2025');
  });

  it('invite à proposer un premier sujet quand la liste est vide', async () => {
    const fixture = TestBed.createComponent(MesSujets);
    fixture.detectChanges();
    http.expectOne('/api/sujets/mes-sujets').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      "Vous n'avez encore proposé aucun sujet.",
    );
  });
});

describe('ProposerSujet', () => {
  let http: HttpTestingController;

  async function creer(anneeActive = true) {
    http = configurer();
    TestBed.inject(AnneeActive).charger();
    http.expectOne('/api/annees/active').flush(
      anneeActive
        ? {
            id: 1,
            libelle: '2025-2026',
            dateDebut: '2025-10-01',
            dateFin: '2026-07-31',
            active: true,
          }
        : null,
    );
    const fixture = TestBed.createComponent(ProposerSujet);
    fixture.detectChanges();
    http.expectOne('/api/filieres').flush(filieres);
    http.expectOne('/api/sujets/domaines').flush(['Génie logiciel', 'Réseaux']);
    await fixture.whenStable();
    fixture.detectChanges();
    const composant = fixture.componentInstance as unknown as {
      groupes: () => { departement: string; filieres: FiliereOption[] }[];
      technologies: () => string[];
      suggestions: () => string[];
      ajouterTechnologie(e: MatChipInputEvent): void;
      retirerTechnologie(t: string): void;
      form: ProposerSujet['form'];
    };
    return { fixture, el: fixture.nativeElement as HTMLElement, composant };
  }

  afterEach(() => http.verify());

  it('regroupe les filières par département', async () => {
    const { el, composant } = await creer();
    expect(el.querySelector('.entete p')!.textContent).toContain(
      "Le sujet est enregistré en brouillon pour l'année 2025-2026. Vous",
    );
    expect(composant.groupes().map((g) => g.departement)).toEqual([
      'Génie informatique',
      'Génie électrique',
    ]);
    expect(composant.groupes()[0].filieres).toHaveLength(2);
  });

  it("n'envoie rien tant que le formulaire est incomplet", async () => {
    const { fixture, el } = await creer();
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    fixture.detectChanges();
    expect(el.textContent).toContain('Le titre est obligatoire.');
    http.expectNone('/api/sujets');
  });

  it('range le formulaire en trois cartes titrées (US-67)', async () => {
    const { el } = await creer();
    const titres = [...el.querySelectorAll('form section.bloc h2')].map((h) => h.textContent);
    expect(titres.map((t) => t?.trim())).toEqual(['Le sujet', 'Public visé', 'Contenu']);
    const contenu = el.querySelector('section[aria-labelledby="titre-contenu"]')!;
    expect(contenu.querySelector('[formcontrolname=description]')).not.toBeNull();
  });

  it('donne le focus au premier champ en erreur, erreurs sous les champs (US-67)', async () => {
    const { fixture, el, composant } = await creer();
    document.body.append(el);
    composant.form.patchValue({ titre: 'Supervision du réseau du campus' });
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    fixture.detectChanges();
    http.expectNone('/api/sujets');
    expect(document.activeElement?.getAttribute('formcontrolname')).toBe('domaine');
    const champ = el.querySelector('[formcontrolname=domaine]')!.closest('mat-form-field')!;
    expect(champ.querySelector('mat-error')?.textContent).toContain('Le domaine est obligatoire.');
    el.remove();
  });

  it('donne le focus au message du serveur après un refus (US-67)', async () => {
    const { fixture, el, composant } = await creer();
    document.body.append(el);
    composant.form.setValue({
      titre: 'Sujet',
      domaine: 'Réseaux',
      nbEtudiants: 1,
      filiereIds: [2],
      description: 'D',
      objectifs: 'O',
      prerequis: '',
    });
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    http
      .expectOne('/api/sujets')
      .flush({ detail: 'Un sujet porte déjà ce titre.' }, { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();
    expect(document.activeElement?.getAttribute('role')).toBe('alert');
    expect(document.activeElement?.textContent).toContain('Un sujet porte déjà ce titre.');
    el.remove();
  });

  it('ajoute les technologies sans doublon et dans la limite autorisée', async () => {
    const { composant } = await creer();
    composant.ajouterTechnologie(jeton(' Angular '));
    composant.ajouterTechnologie(jeton('angular'));
    composant.ajouterTechnologie(jeton(''));
    expect(composant.technologies()).toEqual(['Angular']);
    for (let i = 0; i < MAX_TECHNOLOGIES + 2; i++) {
      composant.ajouterTechnologie(jeton('Outil ' + i));
    }
    expect(composant.technologies()).toHaveLength(MAX_TECHNOLOGIES);
    composant.retirerTechnologie('Angular');
    expect(composant.technologies()).not.toContain('Angular');
  });

  it('associe un libellé au champ de saisie des technologies', async () => {
    const { el } = await creer();
    expect(el.querySelector('label[for=saisie-technologie]')!.textContent).toBe(
      'Ajouter une technologie',
    );
    expect(el.querySelector('input#saisie-technologie')).not.toBeNull();
  });

  it('propose les domaines déjà employés', async () => {
    const { composant } = await creer();
    composant.form.controls.domaine.setValue('rés');
    expect(composant.suggestions()).toEqual(['Réseaux']);
  });

  it('enregistre le brouillon puis ouvre sa fiche', async () => {
    const { fixture, el, composant } = await creer();
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    saisir(el, 'input[formcontrolname=titre]', 'Plateforme de gestion des PFE');
    saisir(el, 'input[formcontrolname=domaine]', 'Génie logiciel');
    saisir(el, 'textarea[formcontrolname=description]', 'Une description');
    saisir(el, 'textarea[formcontrolname=objectifs]', 'Des objectifs');
    composant.form.controls.filiereIds.setValue([1, 2]);
    composant.ajouterTechnologie(jeton('Angular'));
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();

    const requete = http.expectOne({ method: 'POST', url: '/api/sujets' });
    expect(requete.request.body).toEqual({
      titre: 'Plateforme de gestion des PFE',
      domaine: 'Génie logiciel',
      nbEtudiants: 2,
      filiereIds: [1, 2],
      description: 'Une description',
      objectifs: 'Des objectifs',
      prerequis: '',
      technologies: ['Angular'],
    });
    requete.flush(sujet);
    await fixture.whenStable();
    expect(navigation).toHaveBeenCalledWith(['/sujets', 7]);
  });

  it("affiche le refus du serveur et bloque l'envoi sans année active", async () => {
    const { fixture, el, composant } = await creer(false);
    expect(el.querySelector('[role=status]')?.textContent).toContain(
      "Aucune année universitaire n'est active",
    );
    expect(el.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(true);

    composant.form.setValue({
      titre: 'Sujet',
      domaine: 'Réseaux',
      nbEtudiants: 1,
      filiereIds: [2],
      description: 'D',
      objectifs: 'O',
      prerequis: '',
    });
    (fixture.componentInstance as unknown as { enregistrer(): void }).enregistrer();
    http
      .expectOne('/api/sujets')
      .flush(
        { detail: 'Aucune année universitaire active.' },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain(
      'Aucune année universitaire active.',
    );
  });
});

describe('ProposerSujet en modification', () => {
  let http: HttpTestingController;

  async function creer(existant: Sujet) {
    http = configurer();
    TestBed.inject(AnneeActive).charger();
    http.expectOne('/api/annees/active').flush(null);
    const fixture = TestBed.createComponent(ProposerSujet);
    fixture.componentRef.setInput('id', String(existant.id));
    fixture.detectChanges();
    http.expectOne('/api/filieres').flush(filieres);
    http.expectOne('/api/sujets/domaines').flush([]);
    http.expectOne(`/api/sujets/${existant.id}`).flush(existant);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  afterEach(() => http.verify());

  it('reprend le contenu du sujet et enregistre les modifications', async () => {
    const { fixture, el } = await creer(sujet);
    expect(el.querySelector('h1')!.textContent).toContain('Modifier le sujet');
    expect(el.querySelector<HTMLInputElement>('input[formcontrolname=titre]')!.value).toBe(
      'Plateforme de gestion des PFE',
    );
    expect(el.textContent).toContain('Spring Boot');
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    saisir(el, 'input[formcontrolname=titre]', 'Titre corrigé');
    fixture.detectChanges();
    const bouton = el.querySelector<HTMLButtonElement>('button[type=submit]')!;
    expect(bouton.textContent).toContain('Enregistrer les modifications');
    expect(bouton.disabled).toBe(false);
    bouton.click();

    const requete = http.expectOne({ method: 'PUT', url: '/api/sujets/7' });
    expect(requete.request.body).toMatchObject({
      titre: 'Titre corrigé',
      filiereIds: [1],
      technologies: ['Angular', 'Spring Boot'],
      prerequis: '',
    });
    requete.flush({ ...sujet, titre: 'Titre corrigé' });
    await fixture.whenStable();
    expect(navigation).toHaveBeenCalledWith(['/sujets', 7]);
    expect(el.querySelector('a[href="/sujets/7"]')!.textContent).toContain('Annuler');
  });

  it('rappelle le motif du refus', async () => {
    const { el } = await creer({
      ...sujet,
      statut: 'REFUSE',
      motifRefus: 'Objectifs trop vagues.',
    });
    expect(el.querySelector('[role=status]')!.textContent).toContain('Objectifs trop vagues.');
  });

  it("bloque l'envoi d'un sujet qui n'est plus modifiable", async () => {
    const { el } = await creer({ ...sujet, statut: 'VALIDE', modifiable: false });
    expect(el.querySelector('[role=status]')!.textContent).toContain(
      "Ce sujet n'est plus modifiable",
    );
    expect(el.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(true);
  });

  it("dit que l'année du sujet n'est pas active (US-54)", async () => {
    const { el } = await creer({ ...sujet, modifiable: false, raisonVerrou: RAISON });
    expect(el.querySelector('[role=status]')!.textContent).toContain(RAISON);
    expect(el.textContent).not.toContain('il a été soumis ou validé');
  });
});

const RIEN_A_COMPARER: Comparaison = {
  passes: { total: 0, sujets: [] },
  annee: { total: 0, sujets: [] },
  fichier: { total: 0, sujets: [] },
};

describe('FicheSujet', () => {
  let http: HttpTestingController;

  beforeEach(() => (http = configurer()));
  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
    sessionStorage.clear();
  });

  async function creer(s: Sujet) {
    const fixture = TestBed.createComponent(FicheSujet);
    fixture.componentRef.setInput('id', '7');
    fixture.detectChanges();
    http.expectOne('/api/sujets/7').flush(s);
    await fixture.whenStable();
    fixture.detectChanges();
    if (s.decidable) {
      http.expectOne('/api/sujets/7/proches').flush(RIEN_A_COMPARER);
      fixture.detectChanges();
    }
    return fixture.nativeElement as HTMLElement;
  }

  it('affiche le contenu complet du sujet', async () => {
    const el = await creer(sujet);
    expect(el.querySelector('h1')!.textContent).toContain('Plateforme de gestion des PFE');
    expect(el.textContent).toContain('Proposé par Ousmane Brahim');
    expect(el.textContent).toContain('Un binôme');
    expect(el.textContent).toContain('Spring Boot');
    expect(el.textContent).not.toContain('Prérequis');
    expect(el.querySelector('.entreprise')).toBeNull();
  });

  it('présente la fiche en cartes titrées, filières et technologies en étiquettes (US-67)', async () => {
    const el = await creer({ ...sujet, prerequis: 'Bases de Java.' });
    const titres = [...el.querySelectorAll('section.fiche h2')].map((h) => h.textContent?.trim());
    expect(titres).toEqual(['En bref', 'Description', 'Objectifs', 'Prérequis']);
    for (const section of el.querySelectorAll('section.fiche')) {
      const id = section.getAttribute('aria-labelledby')!;
      expect(section.querySelector(`#${id}`)).not.toBeNull();
    }
    const etiquettes = el.querySelectorAll('.resume app-etiquette');
    expect(etiquettes[0].getAttribute('data-etat')).toBe('info');
    expect(etiquettes[0].textContent).toContain('GL');
    expect([...etiquettes].some((e) => e.textContent?.includes('Spring Boot'))).toBe(true);
  });

  it("présente la copie du sujet d'un projet repris (US-80)", async () => {
    const reprise = { annee: '2024-2025', auteurOrigine: 'Idriss Saleh' };
    const el = await creer({ ...sujet, statut: 'AFFECTE', modifiable: false, reprise });
    const texte = el.textContent!.replace(/\s+/g, ' ');
    expect(texte).toContain('Encadré par Ousmane Brahim');
    expect(texte).toContain('Projet repris de 2024-2025 : ce sujet en est la copie');
    expect(texte).toContain("proposé à l'origine par Idriss Saleh");
  });

  it("signale un sujet d'entreprise et son entreprise", async () => {
    const el = await creer({ ...sujet, entreprise: 'Exemple Télécom SA' });
    expect(el.querySelector('.entreprise')!.textContent).toContain(
      "Sujet d'entreprise · Exemple Télécom SA",
    );
  });

  it('propose de modifier ou retirer un sujet modifiable, et seulement lui', async () => {
    const el = await creer(sujet);
    expect(el.querySelector('a[href="/sujets/7/modifier"]')).not.toBeNull();
    expect(el.textContent).toContain('Retirer');
  });

  it("remplace les boutons par une explication hors de l'année active (US-54)", async () => {
    const ferme = { modifiable: false, soumettable: false, decidable: false, raisonVerrou: RAISON };
    for (const s of [sujet, soumis]) {
      const el = await creer({ ...s, ...ferme });
      expect(el.querySelector('.verrou')!.textContent).toContain(RAISON);
      expect(el.querySelector('.entete .actions')).toBeNull();
      expect(el.querySelector('.decision')).toBeNull();
      expect(el.querySelectorAll('button')).toHaveLength(0);
      expect(el.querySelector('h1')!.textContent).toContain(s.titre);
    }
  });

  it('ne propose aucune action sur un sujet validé, et dit qui l’a validé', async () => {
    const el = await creer({
      ...sujet,
      statut: 'VALIDE',
      modifiable: false,
      soumettable: false,
      decideur: { id: 5, nom: 'Mahamat', prenom: 'Zara' },
      dateDecision: '2026-01-20T08:30:00Z',
    });
    expect(el.querySelector('a[href="/sujets/7/modifier"]')).toBeNull();
    expect(el.querySelector('.entete .actions')).toBeNull();
    expect(el.querySelector('.info')!.textContent).toContain(
      'Validé par Zara Mahamat le 20 janvier 2026',
    );
  });

  it('soumet le brouillon après confirmation, puis le montre en attente', async () => {
    const el = await creer(sujet);
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(true));
    bouton(el, 'Soumettre')!.click();
    expect(confirmation.mock.calls[0][0].message).toContain('Vous ne pourrez plus le modifier');
    http
      .expectOne({ method: 'POST', url: '/api/sujets/7/soumission' })
      .flush({ ...soumis, decidable: false });
    await Promise.resolve();
    TestBed.tick();
    expect(el.textContent).toContain('en attente de la décision du responsable de filière');
    expect(bouton(el, 'Soumettre')).toBeUndefined();
    expect(bouton(el, 'Retirer')).toBeUndefined();
  });

  it("ne soumet rien si l'enseignant annule", async () => {
    const el = await creer(sujet);
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
    bouton(el, 'Soumettre')!.click();
    expect(confirmation).toHaveBeenCalledOnce();
    http.expectNone('/api/sujets/7/soumission');
    expect(bouton(el, 'Soumettre')).toBeDefined();
  });

  it("ramène l'auteur à ses sujets et le responsable à la liste à valider", async () => {
    connecter(3, 'ENSEIGNANT');
    let el = await creer(sujet);
    expect(el.querySelector('a.retour')!.getAttribute('href')).toBe('/sujets');
    TestBed.resetTestingModule();
    http = configurer();
    connecter(5, 'RESPONSABLE');
    el = await creer(soumis);
    expect(el.querySelector('a.retour')!.getAttribute('href')).toBe('/sujets/a-valider');
    expect(el.querySelector('a.retour')!.textContent).toContain('Sujets à valider');
  });

  it('ne montre la décision qu’au responsable qui peut la prendre', async () => {
    const el = await creer({ ...soumis, decidable: false });
    expect(el.querySelector('.decision')).toBeNull();
    expect(el.textContent).toContain('Soumis le 16 janvier 2026');
  });

  it('valide le sujet soumis', async () => {
    const el = await creer(soumis);
    bouton(el, 'Valider')!.click();
    http
      .expectOne({ method: 'POST', url: '/api/sujets/7/validation' })
      .flush({ ...soumis, statut: 'VALIDE', decidable: false });
    await Promise.resolve();
    TestBed.tick();
    expect(el.querySelector('.decision')).toBeNull();
  });

  it('exige un motif pour refuser, puis envoie le motif nettoyé', async () => {
    const el = await creer(soumis);
    saisir(el, 'textarea', '   ');
    bouton(el, 'Refuser')!.click();
    http.expectNone('/api/sujets/7/refus');
    TestBed.tick();
    expect(el.querySelector('mat-error')!.textContent).toContain('Indiquez le motif du refus.');

    saisir(el, 'textarea', '  Objectifs trop vagues.  ');
    bouton(el, 'Refuser')!.click();
    const requete = http.expectOne({ method: 'POST', url: '/api/sujets/7/refus' });
    expect(requete.request.body).toEqual({ motif: 'Objectifs trop vagues.' });
    requete.flush({
      ...soumis,
      statut: 'REFUSE',
      decidable: false,
      motifRefus: 'Objectifs trop vagues.',
    });
  });

  it('affiche le refus du serveur quand un autre responsable a déjà décidé', async () => {
    const el = await creer(soumis);
    bouton(el, 'Valider')!.click();
    http
      .expectOne('/api/sujets/7/validation')
      .flush(
        { detail: "Ce sujet n'attend plus de décision : il a déjà été traité." },
        { status: 409, statusText: 'Conflict' },
      );
    TestBed.tick();
    expect(el.querySelector('[role=alert]')!.textContent).toContain("n'attend plus de décision");
    expect(bouton(el, 'Valider')!.disabled).toBe(false);
  });

  it('ramène au catalogue celui qui consulte un sujet validé', async () => {
    connecter(9, 'ENSEIGNANT');
    const el = await creer({ ...sujet, statut: 'VALIDE', modifiable: false, soumettable: false });
    expect(el.querySelector('a.retour')!.getAttribute('href')).toBe('/catalogue');
  });

  it('rappelle au responsable le motif d’un premier refus', async () => {
    const el = await creer({ ...soumis, motifRefus: 'Trop vague.' });
    expect(el.querySelector('.alerte')!.textContent).toContain(
      'Refusé une première fois pour ce motif',
    );
  });

  it('retire le sujet après confirmation puis revient à la liste', async () => {
    const el = await creer(sujet);
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(true));
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    [...el.querySelectorAll('button')].find((b) => b.textContent!.includes('Retirer'))!.click();
    expect(confirmation.mock.calls[0][0].message).toContain('Plateforme de gestion des PFE');
    http.expectOne({ method: 'DELETE', url: '/api/sujets/7' }).flush(null);
    expect(navigation).toHaveBeenCalledWith(['/sujets']);
  });

  it("ne retire rien si l'enseignant annule", async () => {
    const el = await creer(sujet);
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
    [...el.querySelectorAll('button')].find((b) => b.textContent!.includes('Retirer'))!.click();
    expect(confirmation).toHaveBeenCalledOnce();
    http.expectNone({ method: 'DELETE', url: '/api/sujets/7' });
  });

  it("montre le motif d'un refus", async () => {
    const el = await creer({
      ...sujet,
      statut: 'REFUSE',
      motifRefus: 'Trop proche du sujet 2024.',
    });
    expect(el.querySelector('[role=status]')!.textContent).toContain('Trop proche du sujet 2024.');
  });

  it('signale un sujet introuvable', async () => {
    const fixture = TestBed.createComponent(FicheSujet);
    fixture.componentRef.setInput('id', '99');
    fixture.detectChanges();
    http
      .expectOne('/api/sujets/99')
      .flush({ detail: 'Sujet introuvable.' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(
      (fixture.nativeElement as HTMLElement).querySelector('[role=alert]')!.textContent,
    ).toContain('Sujet introuvable.');
  });
});

describe('SujetsAValider', () => {
  let http: HttpTestingController;

  beforeEach(() => (http = configurer()));
  afterEach(() => http.verify());

  const ligne: SujetAValider = {
    id: 7,
    titre: 'Plateforme de gestion des PFE',
    domaine: 'Génie logiciel',
    nbEtudiants: 1,
    filieres: [{ id: 1, code: 'GL', nom: 'Génie logiciel' }],
    auteur: { id: 3, nom: 'Brahim', prenom: 'Ousmane' },
    entreprise: 'Exemple Télécom SA',
    dateSoumission: '2026-01-16T09:00:00Z',
    dejaRefuse: true,
  };

  it('liste les sujets soumis avec leur auteur et un lien vers leur fiche', async () => {
    const fixture = TestBed.createComponent(SujetsAValider);
    fixture.detectChanges();
    http.expectOne('/api/sujets/a-valider').flush([ligne]);
    http.expectOne('/api/sujets/a-valider/proches').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('a.titre')!.getAttribute('href')).toBe('/sujets/7');
    expect(el.textContent).toContain('Ousmane Brahim');
    expect(el.textContent).toContain('Corrigé après refus');
    expect(el.textContent).toContain('16 janv. 2026');
    expect(el.querySelector('td .entreprise')!.textContent).toContain('Exemple Télécom SA');
  });

  it('dit quand rien n’attend de décision', async () => {
    const fixture = TestBed.createComponent(SujetsAValider);
    fixture.detectChanges();
    http.expectOne('/api/sujets/a-valider').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      "Aucun sujet n'attend votre décision.",
    );
  });
});

describe('Catalogue', () => {
  let http: HttpTestingController;

  beforeEach(() => (http = configurer()));
  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  const gl = { id: 1, code: 'GL', nom: 'Génie logiciel' };
  const carte = {
    id: 7,
    titre: 'Plateforme de gestion des PFE',
    apercu: 'Une description',
    domaine: 'Génie logiciel',
    nbEtudiants: 2,
    filieres: [gl],
    technologies: ['Angular', 'Spring Boot'],
    encadrant: { id: 3, nom: 'Brahim', prenom: 'Ousmane' },
    entreprise: null,
  };
  const reponse: ReponseCatalogue = {
    annee: '2025-2026',
    filiereImposee: null,
    totalVisible: 3,
    sujets: [carte, { ...carte, id: 8, titre: 'Supervision solaire', domaine: 'Énergie' }],
    facettes: {
      filieres: [gl, { id: 2, code: 'RT', nom: 'Réseaux' }],
      domaines: ['Énergie', 'Génie logiciel'],
      technologies: ['Angular', 'Spring Boot'],
      encadrants: [{ id: 3, nom: 'Brahim', prenom: 'Ousmane' }],
    },
    binomesAutorises: null,
  };

  function creer() {
    const fixture = TestBed.createComponent(Catalogue);
    fixture.detectChanges();
    return fixture;
  }

  function filtres(fixture: { componentInstance: Catalogue }): FormGroup {
    return (fixture.componentInstance as unknown as { filtres: FormGroup }).filtres;
  }

  function charger(
    fixture: ReturnType<typeof creer>,
    r: ReponseCatalogue,
    url = '/api/sujets/catalogue',
  ) {
    http.expectOne(url).flush(r);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it("montre à l'étudiant les sujets de sa filière, sans filtre de filière", () => {
    const fixture = creer();
    const el = charger(fixture, { ...reponse, filiereImposee: gl, totalVisible: 2 });
    expect(el.textContent).toContain('ouverts à votre filière, GL – Génie logiciel');
    expect(el.textContent).not.toContain('Filière');
    expect(el.querySelectorAll('li.carte').length).toBe(2);
    expect(el.querySelector('li.carte a.titre')!.getAttribute('href')).toBe('/sujets/7');
    expect(el.querySelector('li.carte')!.textContent).toContain('Ousmane Brahim');
    expect(el.querySelector('[role=status]')!.textContent).toContain('2 sujets');
    expect(el.querySelectorAll('li.carte .entreprise').length).toBe(0);
    expect(el.querySelectorAll('li.carte .seul').length).toBe(0);
  });

  it('place les filtres sur une ligne au-dessus de la liste, avec le décompte (US-67)', () => {
    const fixture = creer();
    const el = charger(fixture, reponse);
    const barre = el.querySelector('form[aria-label="Filtrer les sujets"] app-barre-filtres')!;
    expect(barre.querySelectorAll('.champs mat-form-field')).toHaveLength(5);
    expect(barre.querySelector('.decompte')?.textContent).toContain('2 sujets');
    // La barre précède la liste dans l'ordre du document, donc au clavier.
    const liste = el.querySelector('ul.cartes')!;
    expect(barre.compareDocumentPosition(liste) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('montre filières et technologies en étiquettes, le nom de la filière pour les lecteurs d’écran', () => {
    const fixture = creer();
    const el = charger(fixture, reponse);
    const etiquettes = el.querySelectorAll('li.carte')[0].querySelectorAll('.codes app-etiquette');
    expect([...etiquettes].map((e) => e.getAttribute('data-etat'))).toEqual([
      'info',
      'neutre',
      'neutre',
    ]);
    expect(etiquettes[0].querySelector('.cdk-visually-hidden')?.textContent).toBe(
      ' – Génie logiciel',
    );
    expect(etiquettes[1].textContent).toContain('Angular');
  });

  it('prévient que les sujets pour deux sont réalisés seuls quand la filière interdit les binômes', () => {
    const fixture = creer();
    const el = charger(fixture, {
      ...reponse,
      filiereImposee: gl,
      binomesAutorises: false,
      sujets: [reponse.sujets[0], { ...reponse.sujets[1], nbEtudiants: 1 }],
    });
    const mentions = el.querySelectorAll('li.carte .seul');
    expect(mentions.length).toBe(1);
    expect(mentions[0].textContent).toContain('Réalisé seul dans votre filière cette année');
  });

  it("signale les sujets d'entreprise dans le catalogue", () => {
    const fixture = creer();
    const el = charger(fixture, {
      ...reponse,
      sujets: [{ ...reponse.sujets[0], entreprise: 'Exemple Énergie SARL' }, reponse.sujets[1]],
    });
    const badges = el.querySelectorAll('li.carte .entreprise');
    expect(badges.length).toBe(1);
    expect(badges[0].textContent).toContain('Exemple Énergie SARL');
  });

  it('relance la recherche à chaque filtre et permet de tout effacer', () => {
    const fixture = creer();
    let el = charger(fixture, reponse);
    expect(el.textContent).toContain('Filière');
    expect(el.textContent).not.toContain('Effacer les filtres');

    filtres(fixture).patchValue({ domaine: 'Énergie', encadrant: 3 });
    // Chaque champ modifié relance une requête ; la précédente, devenue inutile, est annulée.
    expect(http.expectOne('/api/sujets/catalogue?domaine=%C3%89nergie').cancelled).toBe(true);
    el = charger(
      fixture,
      { ...reponse, sujets: [reponse.sujets[1]] },
      '/api/sujets/catalogue?domaine=%C3%89nergie&encadrant=3',
    );
    expect(el.querySelector('[role=status]')!.textContent).toContain('1 sujet sur 3');

    [...el.querySelectorAll('button')].find((b) => b.textContent!.includes('Effacer'))!.click();
    el = charger(fixture, reponse);
    expect(filtres(fixture).getRawValue()).toEqual({
      texte: '',
      filiere: 0,
      domaine: '',
      technologie: '',
      encadrant: 0,
    });
    expect(el.textContent).not.toContain('Effacer les filtres');
  });

  it('attend la fin de la frappe avant de chercher un mot-clé', () => {
    vi.useFakeTimers();
    const fixture = creer();
    charger(fixture, reponse);
    filtres(fixture).controls['texte'].setValue('  pharma');
    vi.advanceTimersByTime(DELAI_RECHERCHE_MS - 50);
    http.expectNone((r) => r.url === '/api/sujets/catalogue');
    vi.advanceTimersByTime(50);
    const requete = http.expectOne((r) => r.url === '/api/sujets/catalogue');
    expect(requete.request.params.get('texte')).toBe('pharma');
    requete.flush(reponse);
  });

  it('distingue un catalogue vide, des filtres sans résultat et une année fermée', () => {
    let fixture = creer();
    let el = charger(fixture, { ...reponse, filiereImposee: gl, totalVisible: 0, sujets: [] });
    expect(el.querySelector('.vide')!.textContent).toContain(
      "Aucun sujet n'a encore été validé pour votre filière.",
    );

    fixture = creer();
    el = charger(fixture, { ...reponse, sujets: [] });
    expect(el.querySelector('.vide')!.textContent).toContain(
      'Aucun sujet ne correspond à ces filtres.',
    );

    fixture = creer();
    el = charger(fixture, { ...reponse, annee: null, totalVisible: 0, sujets: [] });
    expect(el.querySelector('.info')!.textContent).toContain(
      "Aucune année universitaire n'est ouverte",
    );
    expect(el.querySelector('form')).toBeNull();
  });

  it('affiche une erreur puis réessaie', () => {
    const fixture = creer();
    http
      .expectOne('/api/sujets/catalogue')
      .flush(
        { detail: "Votre compte n'est rattaché à aucune filière : contactez la scolarité." },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role=alert]')!.textContent).toContain('contactez la scolarité');
    [...el.querySelectorAll('button')].find((b) => b.textContent!.includes('Réessayer'))!.click();
    charger(fixture, reponse);
    expect(el.querySelector('[role=alert]')).toBeNull();
  });
});
