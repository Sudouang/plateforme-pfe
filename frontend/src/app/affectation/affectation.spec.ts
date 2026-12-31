import type { MockInstance } from 'vitest';
import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { OverlayContainer } from '@angular/cdk/overlay';
import { ApplicationRef, LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Affectation, lireMoyenne, ordinal, repartition, sujetsCompatibles } from './affectation';
import {
  FiliereAffectation,
  FilieresAffectation,
  Moyennes,
  ResultatAffectation,
  SujetLibre,
} from './affectation.api';
import { Confirmation } from '../commun/confirmation';
import { of } from 'rxjs';

registerLocaleData(localeFr);

const gl: FiliereAffectation = {
  filiereId: 1,
  code: 'GL',
  nom: 'Génie logiciel',
  dateLimite: '2026-03-15',
  voeuxClos: true,
  groupesAvecVoeux: 2,
  lanceeLe: null,
  affectes: 0,
  nonAffectes: 0,
  publieeLe: null,
  tauxPremierVoeu: null,
  etudiantsNonAffectes: null,
};

const rt: FiliereAffectation = {
  ...gl,
  filiereId: 2,
  code: 'RT',
  nom: 'Réseaux',
  dateLimite: null,
};

const pret: ResultatAffectation = {
  annee: '2025-2026',
  filiereId: 1,
  code: 'GL',
  nom: 'Génie logiciel',
  dateLimite: '2026-03-15',
  voeuxClos: true,
  groupesAvecVoeux: 2,
  moyennesManquantes: [],
  lancement: null,
  publication: null,
  lignes: [],
  sansVoeux: [{ etudiantId: 9, membres: [{ nom: 'Ousmane Yaya', matricule: 'GL-006' }] }],
  aReprendre: [],
  statistiques: null,
  binomesInterdits: false,
  sujetsLibres: [],
};

const biblio: SujetLibre = {
  id: 6,
  titre: 'Bibliothèque numérique',
  nbEtudiants: 1,
  encadrantId: 3,
  encadrant: 'Hawa Ahmat',
  entreprise: null,
  placesRestantes: 1,
};

const covoit: SujetLibre = {
  id: 7,
  titre: 'Plateforme de covoiturage',
  nbEtudiants: 2,
  encadrantId: 4,
  encadrant: 'Moussa Idriss',
  entreprise: null,
  placesRestantes: 0,
};

const affecte: ResultatAffectation = {
  ...pret,
  lancement: {
    lanceePar: 'Brahim Oumar',
    lanceeLe: '2026-03-16T09:30:00Z',
    graine: 123456789,
    dureeMs: 42,
  },
  lignes: [
    {
      ordre: 1,
      groupeId: 10,
      membres: [{ nom: 'Ali Saleh', matricule: 'GL-001' }],
      moyenne: 16,
      sujet: {
        id: 5,
        titre: 'Gestion de stock',
        encadrantId: 3,
        encadrant: 'Hawa Ahmat',
        entreprise: null,
      },
      rangVoeu: 1,
      nbVoeux: 2,
      manuel: false,
      depassement: false,
      sansVoeux: false,
    },
    {
      ordre: 2,
      groupeId: 11,
      membres: [
        { nom: 'Issa Abakar', matricule: 'GL-004' },
        { nom: 'Zara Djibrine', matricule: 'GL-005' },
      ],
      moyenne: 13.5,
      sujet: null,
      rangVoeu: null,
      nbVoeux: 1,
      manuel: false,
      depassement: false,
      sansVoeux: false,
    },
  ],
  sujetsLibres: [biblio, covoit],
  statistiques: {
    groupesAvecVoeux: 2,
    parRang: [1, 0, 0, 0, 0],
    horsVoeux: 0,
    sansSujet: 1,
    tauxPremierVoeu: 50,
    etudiants: 4,
    etudiantsAffectes: 1,
  },
};

const publie: ResultatAffectation = {
  ...affecte,
  publication: { publieePar: 'Brahim Oumar', publieeLe: '2026-03-17T10:00:00Z' },
};

const moyennes: Moyennes = {
  annee: '2025-2026',
  filiereId: 1,
  code: 'GL',
  nom: 'Génie logiciel',
  etudiants: [
    {
      etudiantId: 7,
      matricule: 'GL-001',
      nom: 'Saleh',
      prenom: 'Ali',
      moyenne: 16,
      saisiePar: 'Brahim Oumar',
      saisieLe: '2026-03-01T08:00:00Z',
    },
    {
      etudiantId: 8,
      matricule: 'GL-002',
      nom: 'Haroun',
      prenom: 'Fatimé',
      moyenne: null,
      saisiePar: null,
      saisieLe: null,
    },
  ],
};

function boutonNomme(el: HTMLElement, texte: string): HTMLButtonElement {
  return [...el.querySelectorAll('button')].find((b) => b.textContent!.includes(texte))!;
}

describe('Affectation', () => {
  let http: HttpTestingController;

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
  });
  afterEach(() => http.verify());

  function ouvrir(filieres: FiliereAffectation[], resultat?: ResultatAffectation) {
    const fixture = TestBed.createComponent(Affectation);
    fixture.detectChanges();
    http
      .expectOne('/api/affectations')
      .flush({ annee: '2025-2026', filieres } satisfies FilieresAffectation);
    if (resultat) {
      http.expectOne(`/api/affectations/${resultat.filiereId}`).flush(resultat);
      http.expectOne(`/api/moyennes/${resultat.filiereId}`).flush(moyennes);
    }
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  it('dit combien d’étudiants reprennent un projet (US-80)', () => {
    const texte = (n: number) =>
      ouvrir([gl], { ...affecte, etudiantsRepris: n }).el.textContent!.replace(/\s+/g, ' ');
    expect(texte(1)).toContain("1 étudiant reprend un projet d'une année passée");
    expect(texte(2)).toContain("2 étudiants reprennent un projet d'une année passée");
    expect(texte(0)).not.toContain("d'une année passée");
  });

  describe('étudiants dont le projet attend d’être repris (US-80)', () => {
    const attente = {
      etudiantId: 14,
      membres: [{ nom: 'Abdel Mahamat', matricule: 'GL-014' }],
      titre: 'Capteurs',
      annee: '2024-2025',
    };
    const avec = { ...affecte, aReprendre: [attente] };
    let confirmer: MockInstance<Confirmation['demander']>;
    beforeEach(() => (confirmer = vi.spyOn(Confirmation.prototype, 'demander')));
    afterEach(() => confirmer.mockRestore());
    const section = (el: HTMLElement) =>
      el.querySelector('section[aria-labelledby="titre-a-reprendre"]') as HTMLElement;
    const choisirSujet = (el: HTMLElement, fixture: { detectChanges(): void }) => {
      (
        el.querySelector(
          'button[aria-label="Attribuer un sujet à Abdel Mahamat"]',
        ) as HTMLButtonElement
      ).click();
      fixture.detectChanges();
      const liste = el.querySelector(
        'select[aria-label="Sujet pour Abdel Mahamat"]',
      ) as HTMLSelectElement;
      liste.value = '6';
      liste.dispatchEvent(new Event('change'));
      fixture.detectChanges();
      boutonNomme(el, 'Attribuer').click();
    };

    it('les nomme à part, avec le lien, et l’action seulement après le lancement', () => {
      const avant = ouvrir([gl], { ...pret, aReprendre: [attente] }).el;
      expect(section(avant).textContent).toContain('Projets à reprendre (1)');
      expect(section(avant).textContent).toContain('Abdel Mahamat');
      expect(section(avant).textContent).toContain('« Capteurs », 2024-2025');
      expect(section(avant).querySelector('a[href="/projets-repris"]')).not.toBeNull();
      expect(section(avant).querySelector('button')).toBeNull();
      expect(section(ouvrir([gl], avec).el).querySelector('button')).not.toBeNull();
      expect(section(ouvrir([gl], affecte).el)).toBeNull();
    });

    it('attribue un nouveau sujet après confirmation seulement', () => {
      const { fixture, el } = ouvrir([gl], avec);
      confirmer.mockReturnValueOnce(of(false));
      choisirSujet(el, fixture);
      http.expectNone('/api/affectations/1/etudiants/14');
      confirmer.mockClear();
      confirmer.mockReturnValueOnce(of(true));
      boutonNomme(el, 'Attribuer').click();
      expect(confirmer.mock.calls[0][0].message).toContain(
        'son ancien projet, « Capteurs » (2024-2025), ne sera plus à reprendre cette année',
      );
      const requete = http.expectOne('/api/affectations/1/etudiants/14');
      expect(requete.request.body).toEqual({ sujetId: 6, forcer: false, renoncerReprise: true });
      requete.flush(affecte);
      http.expectOne('/api/affectations').flush({ annee: '2025-2026', filieres: [gl] });
      fixture.detectChanges();
      expect(section(el)).toBeNull();
    });

    it('relit le résultat quand l’étudiant a été repris entre-temps', () => {
      const { fixture, el } = ouvrir([gl], avec);
      confirmer.mockReturnValueOnce(of(true));
      choisirSujet(el, fixture);
      http
        .expectOne('/api/affectations/1/etudiants/14')
        .flush({ detail: 'Ce groupe reprend un projet.' }, { status: 409, statusText: 'Conflict' });
      http.expectOne('/api/affectations/1').flush({ ...affecte, etudiantsRepris: 1 });
      fixture.detectChanges();
      expect(section(el)).toBeNull();
      expect(el.textContent).toContain("reprend un projet d'une année passée");
    });
  });

  it('lance l’affectation de la seule filière et affiche le résultat', () => {
    const { fixture, el } = ouvrir([gl], pret);
    expect(el.textContent).toContain('date limite : 15 mars 2026');
    expect(el.textContent).toContain('Pas encore lancée');
    expect(el.textContent).toContain('Ousmane Yaya');

    boutonNomme(el, "Lancer l'affectation").click();
    const requete = http.expectOne('/api/affectations/1/lancement');
    expect(requete.request.method).toBe('POST');
    requete.flush(affecte);
    http.expectOne('/api/affectations').flush({
      annee: '2025-2026',
      filieres: [{ ...gl, lanceeLe: '2026-03-16T09:30:00Z', affectes: 1, nonAffectes: 1 }],
    });
    fixture.detectChanges();

    expect(el.textContent).toContain('1 affecté');
    expect(el.textContent).toContain('1 sans sujet');
    expect(el.textContent).toContain('Lancée par Brahim Oumar');
    expect(el.textContent).toContain('Tirage au sort des ex aequo n° 123456789');
    const lignes = el.querySelectorAll('table[aria-label="Résultat de l\'affectation"] tbody tr');
    expect(lignes.length).toBe(2);
    expect(lignes[0].textContent).toContain('Gestion de stock');
    expect(lignes[0].textContent).toContain('1er sur 2');
    expect(lignes[1].textContent).toContain('Issa Abakar');
    expect(lignes[1].textContent).toContain('13,50');
    expect(lignes[1].textContent).toContain("Aucun de ses vœux n'était encore libre");
    expect(boutonNomme(el, "Relancer l'affectation")).toBeTruthy();
  });

  it('demande confirmation avant de relancer', () => {
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
    const { el } = ouvrir([{ ...gl, lanceeLe: '2026-03-16T09:30:00Z' }], affecte);
    boutonNomme(el, "Relancer l'affectation").click();
    expect(confirmation.mock.calls[0][0].message).toContain('remplace le résultat actuel');
    expect(confirmation.mock.calls[0][0].message).not.toContain('ajustement');
    http.expectNone('/api/affectations/1/lancement');
    confirmation.mockRestore();
  });

  it('bloque le lancement tant que des moyennes manquent ou que les vœux sont ouverts', () => {
    const { fixture, el } = ouvrir([gl], {
      ...pret,
      moyennesManquantes: [{ nom: 'Fatimé Haroun', matricule: 'GL-002' }],
    });
    expect(el.textContent).toContain("1 étudiant ayant formulé des vœux n'a pas de moyenne");
    expect(boutonNomme(el, "Lancer l'affectation").disabled).toBe(true);

    fixture.componentInstance['resultat'].set({ ...pret, voeuxClos: false });
    fixture.detectChanges();
    expect(el.textContent).toContain('Les vœux sont ouverts jusqu');
    expect(boutonNomme(el, "Lancer l'affectation").disabled).toBe(true);
  });

  it('choisit une filière parmi plusieurs', () => {
    const { fixture, el } = ouvrir([gl, rt]);
    expect(el.textContent).toContain('Date limite non fixée');
    expect(el.querySelector('#titre-detail')).toBeNull();
    (
      el.querySelector('button[aria-label="Ouvrir l\'affectation de RT"]') as HTMLButtonElement
    ).click();
    http
      .expectOne('/api/affectations/2')
      .flush({ ...pret, filiereId: 2, code: 'RT', dateLimite: null });
    http.expectOne('/api/moyennes/2').flush({ ...moyennes, filiereId: 2 });
    fixture.detectChanges();
    expect(el.querySelector('#titre-detail')!.textContent).toContain('RT');
    expect(el.textContent).toContain("n'est pas fixée");
  });

  it('enregistre une moyenne saisie à la française', async () => {
    const { fixture, el } = ouvrir([gl], pret);
    fixture.componentInstance['onglet'].set(1);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const champ = el.querySelector(
      'input[aria-label="Moyenne de Fatimé Haroun"]',
    ) as HTMLInputElement;
    const enregistrer = el.querySelector(
      'button[aria-label="Enregistrer la moyenne de Fatimé Haroun"]',
    ) as HTMLButtonElement;
    expect(enregistrer.disabled).toBe(true);
    champ.value = '21';
    champ.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(champ.getAttribute('aria-invalid')).toBe('true');
    expect(enregistrer.disabled).toBe(true);

    champ.value = '14,25';
    champ.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    enregistrer.click();
    const requete = http.expectOne('/api/moyennes/1/8');
    expect(requete.request.body).toEqual({ moyenne: 14.25 });
    requete.flush({ ...moyennes.etudiants[1], moyenne: 14.25, saisiePar: 'Brahim Oumar' });
    http.expectOne('/api/affectations/1').flush(pret);
    fixture.detectChanges();
    expect(champ.value).toBe('14,25');
    expect(el.textContent).toContain('2 moyennes sur 2');
  });

  it('lit une moyenne au format français ou anglais', () => {
    expect(lireMoyenne('12,5')).toBe(12.5);
    expect(lireMoyenne(' 20 ')).toBe(20);
    expect(lireMoyenne('')).toBeNull();
    for (const faux of ['20,5', '1e1', '12,345', '-3', 'abc', '100']) {
      expect(lireMoyenne(faux)).toBeUndefined();
    }
    expect(ordinal(1)).toBe('1er');
    expect(ordinal(3)).toBe('3e');
  });

  it('ajuste un groupe avec un sujet libre de sa taille, en confirmant le dépassement', () => {
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(true));
    const { fixture, el } = ouvrir([{ ...gl, lanceeLe: '2026-03-16T09:30:00Z' }], affecte);
    (
      el.querySelector('button[aria-label="Ajuster le sujet du groupe n° 2"]') as HTMLButtonElement
    ).click();
    fixture.detectChanges();
    const liste = el.querySelector(
      'select[aria-label="Nouveau sujet du groupe n° 2"]',
    ) as HTMLSelectElement;
    const options = [...liste.options].map((o) => o.textContent!.trim());
    expect(options).toEqual([
      'Choisir un sujet libre…',
      'Plateforme de covoiturage — Moussa Idriss (complet)',
    ]);
    liste.value = '7';
    liste.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    boutonNomme(el, 'Appliquer').click();
    expect(confirmation.mock.calls[0][0].message).toContain(
      "Moussa Idriss a atteint sa capacité d'encadrement",
    );
    const requete = http.expectOne('/api/affectations/1/groupes/11');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({ sujetId: 7, forcer: true });
    const lignes = affecte.lignes.map((l) =>
      l.groupeId === 11
        ? {
            ...l,
            sujet: { ...covoit, encadrantId: 4 },
            manuel: true,
            depassement: true,
          }
        : l,
    );
    requete.flush({ ...affecte, lignes, sujetsLibres: [biblio] });
    http.expectOne('/api/affectations').flush({ annee: '2025-2026', filieres: [gl] });
    fixture.detectChanges();
    const ligne = el.querySelectorAll('table[aria-label="Résultat de l\'affectation"] tbody tr')[1];
    expect(ligne.textContent).toContain('Plateforme de covoiturage');
    expect(ligne.textContent).toContain('hors vœux');
    expect(ligne.textContent).toContain('ajusté');
    expect(ligne.textContent).toContain('capacité dépassée');
    expect(el.querySelector('select')).toBeNull();
    confirmation.mockRestore();
  });

  it('retire le sujet d’un groupe sans confirmation tant que rien n’est publié', () => {
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander');
    const { fixture, el } = ouvrir([gl], affecte);
    (
      el.querySelector('button[aria-label="Ajuster le sujet du groupe n° 1"]') as HTMLButtonElement
    ).click();
    fixture.detectChanges();
    const liste = el.querySelector('select') as HTMLSelectElement;
    expect([...liste.options].map((o) => o.value)).toEqual(['', '6', 'aucun']);
    liste.value = 'aucun';
    liste.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    boutonNomme(el, 'Appliquer').click();
    expect(confirmation).not.toHaveBeenCalled();
    expect(http.expectOne('/api/affectations/1/groupes/10').request.body).toEqual({
      sujetId: null,
      forcer: false,
    });
    confirmation.mockRestore();
  });

  it('publie l’affectation après confirmation, puis empêche de la relancer', () => {
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(true));
    const { fixture, el } = ouvrir([gl], affecte);
    boutonNomme(el, "Publier l'affectation").click();
    const message = confirmation.mock.calls[0][0].message;
    expect(message).toContain("Publier l'affectation de GL ? 1 projet sera créé");
    expect(message).toContain('1 groupe reste sans sujet');
    expect(message).toContain('ne pourra plus être relancée');
    const requete = http.expectOne('/api/affectations/1/publication');
    expect(requete.request.method).toBe('POST');
    requete.flush(publie);
    http.expectOne('/api/affectations').flush({
      annee: '2025-2026',
      filieres: [{ ...gl, lanceeLe: '2026-03-16T09:30:00Z', publieeLe: '2026-03-17T10:00:00Z' }],
    });
    fixture.detectChanges();
    expect(el.textContent).toContain('Publiée par Brahim Oumar le 17 mars 2026');
    expect(el.textContent).toContain('Publiée le');
    expect(boutonNomme(el, "Publier l'affectation")).toBeUndefined();
    expect(boutonNomme(el, "Relancer l'affectation").disabled).toBe(true);
    confirmation.mockRestore();
  });

  it('un double clic sur « Publier » n’ouvre qu’un dialogue et ne publie qu’une fois', async () => {
    // Le vrai service et le vrai dialogue, chargé à la demande : contrairement à confirm(), il ne
    // bloque pas la page, et le second clic arrive pendant que le premier dialogue s'ouvre.
    const { fixture, el } = ouvrir([gl], affecte);
    const bouton = boutonNomme(el, "Publier l'affectation");
    bouton.click();
    bouton.click();
    const conteneur = TestBed.inject(OverlayContainer).getContainerElement();
    const attendre = async (condition: () => boolean) => {
      for (let i = 0; i < 100 && !condition(); i++) {
        TestBed.inject(ApplicationRef).tick();
        await new Promise((r) => setTimeout(r, 10));
      }
    };
    await attendre(() => !!conteneur.querySelector('mat-dialog-container h2')?.textContent?.trim());
    expect(conteneur.querySelectorAll('mat-dialog-container').length).toBe(1);
    expect(conteneur.querySelector('h2')?.textContent).toContain("Publier l'affectation");
    const confirmer = conteneur.querySelector('button.confirmer') as HTMLButtonElement;
    expect(confirmer.textContent?.trim()).toBe('Publier');
    confirmer.click();
    confirmer.click();
    await attendre(() => conteneur.querySelector('mat-dialog-container') === null);
    fixture.detectChanges();
    // Pendant l'envoi, le bouton est désactivé : un nouveau clic ne fait rien.
    expect(boutonNomme(el, "Publier l'affectation").disabled).toBe(true);
    boutonNomme(el, "Publier l'affectation").click();
    http.expectOne('/api/affectations/1/publication').flush(publie);
    http.expectOne('/api/affectations').flush({
      annee: '2025-2026',
      filieres: [{ ...gl, lanceeLe: '2026-03-16T09:30:00Z', publieeLe: '2026-03-17T10:00:00Z' }],
    });
  });

  it('prévient qu’un ajustement après publication s’applique tout de suite', () => {
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
    const { fixture, el } = ouvrir([gl], publie);
    (
      el.querySelector('button[aria-label="Ajuster le sujet du groupe n° 1"]') as HTMLButtonElement
    ).click();
    fixture.detectChanges();
    const liste = el.querySelector('select') as HTMLSelectElement;
    liste.value = '6';
    liste.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    boutonNomme(el, 'Appliquer').click();
    expect(confirmation.mock.calls[0][0].message).toContain(
      "est publiée : ce changement s'applique",
    );
    http.expectNone('/api/affectations/1/groupes/10');
    confirmation.mockRestore();
  });

  it('propose à un étudiant seul les sujets pour deux si les binômes sont interdits', () => {
    expect(sujetsCompatibles([biblio, covoit], 1, false)).toEqual([biblio]);
    expect(sujetsCompatibles([biblio, covoit], 1, true)).toEqual([biblio, covoit]);
    expect(sujetsCompatibles([biblio, covoit], 2, true)).toEqual([covoit]);
  });

  it('affiche les statistiques et la répartition des vœux obtenus', () => {
    const { el } = ouvrir(
      [{ ...gl, lanceeLe: '2026-03-16T09:30:00Z', tauxPremierVoeu: 50, etudiantsNonAffectes: 3 }],
      affecte,
    );
    expect(el.textContent).toContain('1er vœu : 50 % · 3 étudiants sans sujet');
    const chiffres = [...el.querySelectorAll('app-carte-indicateur')].map((c) =>
      c.textContent!.replace(/\s+/g, ' '),
    );
    expect(chiffres[0]).toContain('50 %');
    expect(chiffres[0]).toContain('1 groupe sur 2 ayant classé des sujets');
    expect(chiffres[1]).toContain('1 / 4');
    expect(chiffres[2]).toContain('3');
    const barres = el.querySelectorAll('.repartition li');
    expect(barres.length).toBe(7);
    expect(barres[0].textContent).toContain('1er vœu');
    expect(barres[0].textContent).toContain('1 (50 %)');
    // US-67 : barres de la charte, décoratives puisque le nombre est écrit à côté.
    expect((barres[0].querySelector('.rempli') as HTMLElement).style.width).toBe('100%');
    expect(barres[0].querySelector('app-barre-progression')!.getAttribute('aria-hidden')).toBe(
      'true',
    );
    expect(barres[6].textContent).toContain('Sans sujet');
    expect(barres[6].querySelector('app-barre-progression')!.classList).toContain('ton-neutre');
  });

  it('attribue un sujet à un étudiant qui n’a classé aucun sujet', () => {
    const { fixture, el } = ouvrir([gl], affecte);
    expect(el.querySelector('.non-affectes')!.textContent).toContain(
      'Issa Abakar et Zara Djibrine',
    );
    (
      el.querySelector(
        'button[aria-label="Attribuer un sujet à Ousmane Yaya"]',
      ) as HTMLButtonElement
    ).click();
    fixture.detectChanges();
    const liste = el.querySelector(
      'select[aria-label="Sujet pour Ousmane Yaya"]',
    ) as HTMLSelectElement;
    expect([...liste.options].map((o) => o.value)).toEqual(['', '6']);
    liste.value = '6';
    liste.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    boutonNomme(el, 'Attribuer').click();
    const requete = http.expectOne('/api/affectations/1/etudiants/9');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({ sujetId: 6, forcer: false, renoncerReprise: false });
    requete.flush({
      ...affecte,
      sansVoeux: [],
      lignes: [
        ...affecte.lignes,
        {
          ordre: 3,
          groupeId: 12,
          membres: [{ nom: 'Ousmane Yaya', matricule: 'GL-006' }],
          moyenne: null,
          sujet: { ...biblio, encadrantId: 3 },
          rangVoeu: null,
          nbVoeux: 0,
          manuel: true,
          depassement: false,
          sansVoeux: true,
        },
      ],
    });
    http.expectOne('/api/affectations').flush({ annee: '2025-2026', filieres: [gl] });
    fixture.detectChanges();
    const ligne = el.querySelectorAll('table[aria-label="Résultat de l\'affectation"] tbody tr')[2];
    expect(ligne.textContent).toContain('Ousmane Yaya');
    expect(ligne.textContent).toContain('—');
    expect(ligne.textContent).toContain('sans vœux');
  });

  it('exporte le résultat en CSV', () => {
    URL.createObjectURL = vi.fn(() => 'blob:affectation');
    URL.revokeObjectURL = vi.fn();
    const clic = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    const { el } = ouvrir([gl], affecte);
    boutonNomme(el, 'Exporter (CSV)').click();
    http.expectOne('/api/affectations/1/export').flush(new Blob(['Ordre;Matricule']), {
      headers: { 'Content-Disposition': 'attachment; filename="affectation-GL-2025-2026.csv"' },
    });
    expect(clic).toHaveBeenCalled();
    expect((clic.mock.contexts[0] as HTMLAnchorElement).download).toBe(
      'affectation-GL-2025-2026.csv',
    );
    clic.mockRestore();
  });

  it('calcule la répartition sur les groupes ayant classé des sujets', () => {
    expect(repartition(pret)).toEqual([]);
    const barres = repartition(affecte);
    expect(barres.map((b) => b.libelle)).toEqual([
      '1er vœu',
      '2e vœu',
      '3e vœu',
      '4e vœu',
      '5e vœu',
      'Hors vœux',
      'Sans sujet',
    ]);
    expect(barres[0]).toEqual({ libelle: '1er vœu', nombre: 1, part: 50, neutre: false });
    expect(barres[6]).toEqual({ libelle: 'Sans sujet', nombre: 1, part: 50, neutre: true });
  });
});
