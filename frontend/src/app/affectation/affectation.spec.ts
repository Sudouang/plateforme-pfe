import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Affectation, lireMoyenne, ordinal } from './affectation';
import {
  FiliereAffectation,
  FilieresAffectation,
  Moyennes,
  ResultatAffectation,
} from './affectation.api';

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
  lignes: [],
  sansVoeux: [{ nom: 'Ousmane Yaya', matricule: 'GL-006' }],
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
      sujet: { id: 5, titre: 'Gestion de stock', encadrant: 'Hawa Ahmat', entreprise: null },
      rangVoeu: 1,
      nbVoeux: 2,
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
    },
  ],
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
    const confirmation = vi.spyOn(window, 'confirm').mockReturnValue(false);
    const { el } = ouvrir([{ ...gl, lanceeLe: '2026-03-16T09:30:00Z' }], affecte);
    boutonNomme(el, "Relancer l'affectation").click();
    expect(confirmation.mock.calls[0][0]).toContain('remplace le résultat actuel');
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
});
