import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatDialogRef } from '@angular/material/dialog';
import { provideRouter } from '@angular/router';
import { ComparaisonSujet } from './comparaison-sujet';
import { FicheSujet } from './fiche-sujet';
import { ImportSujetsDialog } from './import-sujets-dialog';
import { SujetsAValider } from './sujets-a-valider';
import { Comparaison, GroupeProches, SituationProche, SujetProche } from './sujets.api';

const VIDE: GroupeProches = { total: 0, sujets: [] };
const RIEN: Comparaison = { passes: VIDE, annee: VIDE, fichier: VIDE };
const AUCUN = 'Aucun sujet proche trouvé par les mots. Cela ne prouve pas que';

const proche = (id: number, situation: SituationProche = 'REALISE'): SujetProche => ({
  id,
  ligne: null,
  titre: `Serre ${id}`,
  annee: '2024-2025',
  filieres: ['GL', 'RT'],
  situation,
  mots: ['serre', 'humidité'],
});

function groupe(nombre: number, total = nombre): GroupeProches {
  return { total, sujets: Array.from({ length: nombre }, (_, i) => proche(i + 1)) };
}

const texte = (e: Element | null) => (e?.textContent ?? '').replace(/\s+/g, ' ').trim();

describe('Sujets à comparer (US-57)', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: MatDialogRef, useValue: { close: vi.fn() } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  function comparer(c: Comparaison) {
    const fixture = TestBed.createComponent(ComparaisonSujet);
    fixture.componentRef.setInput('sujetId', 7);
    fixture.detectChanges();
    http.expectOne('/api/sujets/7/proches').flush(c);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  it('montre filières, année, situation et mots en commun, sans pourcentage', () => {
    const { el } = comparer({
      ...RIEN,
      passes: { total: 2, sujets: [proche(1), proche(2, 'JAMAIS_REALISE')] },
      annee: { total: 2, sujets: [proche(3, 'EN_ATTENTE'), proche(4, 'ATTRIBUE')] },
    });
    expect([...el.querySelectorAll('h3')].map(texte)).toEqual([
      'Années passées (2)',
      'Année en cours (2)',
    ]);
    const lignes = [...el.querySelectorAll('li')].map(texte);
    expect(lignes[0]).toContain('Déjà réalisé en 2024-2025');
    expect(lignes[0]).toContain('Filières : GL, RT');
    expect(lignes[0]).toContain('Mots en commun : serre, humidité');
    expect(lignes[1]).toContain('Proposé en 2024-2025, jamais réalisé');
    expect(lignes[2]).toContain('En attente de décision');
    expect(lignes[3]).toContain('Déjà attribué en 2024-2025');
    expect(el.querySelector('li a')!.getAttribute('href')).toBe('/sujets/1');
    expect(el.textContent).not.toContain('%');
  });

  it('montre trois sujets, dit combien il en reste et les ouvre à la demande', () => {
    const { fixture, el } = comparer({ ...RIEN, passes: groupe(20, 23) });
    expect(el.querySelectorAll('li')).toHaveLength(3);
    const bouton = el.querySelector<HTMLButtonElement>('app-sujets-proches button')!;
    expect(texte(bouton)).toBe('Voir les 20 autres');
    expect(bouton.getAttribute('aria-expanded')).toBe('false');
    bouton.click();
    fixture.detectChanges();
    expect(el.querySelectorAll('li')).toHaveLength(20);
    expect(texte(el)).toContain('Les 20 plus proches sont montrés, sur 23.');
    expect(bouton.getAttribute('aria-expanded')).toBe('true');
    bouton.click();
    fixture.detectChanges();
    expect(el.querySelectorAll('li')).toHaveLength(3);
  });

  it('accorde le bouton au singulier et le cache quand tout est montré', () => {
    expect(texte(comparer({ ...RIEN, passes: groupe(4) }).el.querySelector('button'))).toBe(
      "Voir l'autre sujet",
    );
    expect(comparer({ ...RIEN, passes: groupe(3) }).el.querySelector('button')).toBeNull();
  });

  it("dit que l'absence de sujet proche ne prouve rien", () => {
    expect(texte(comparer(RIEN).el)).toContain(`${AUCUN} le sujet est nouveau.`);
  });

  it("garde la décision possible si la comparaison échoue, et permet d'essayer encore", () => {
    const fixture = TestBed.createComponent(ComparaisonSujet);
    fixture.componentRef.setInput('sujetId', 7);
    fixture.detectChanges();
    http.expectOne('/api/sujets/7/proches').flush(null, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(texte(el.querySelector('[role=status]'))).toContain('valider ou refuser ce sujet');
    el.querySelector('button')!.click();
    fixture.detectChanges();
    http.expectOne('/api/sujets/7/proches').flush(RIEN);
    fixture.detectChanges();
    expect(el.querySelector('[role=status]')).toBeNull();
  });

  it("relit la fiche quand l'adresse passe d'un sujet à un autre", () => {
    const fixture = TestBed.createComponent(FicheSujet);
    fixture.componentRef.setInput('id', '7');
    fixture.detectChanges();
    const premiere = http.expectOne('/api/sujets/7');
    fixture.componentRef.setInput('id', '8');
    fixture.detectChanges();
    expect(premiere.cancelled).toBe(true);
    http.expectOne('/api/sujets/8').flush(null, { status: 404, statusText: 'Introuvable' });
  });

  describe('dans la liste à valider', () => {
    const ligne = {
      id: 7,
      titre: 'Serre connectée',
      domaine: 'Énergie',
      nbEtudiants: 1,
      filieres: [],
      auteur: { id: 3, nom: 'Brahim', prenom: 'Ousmane' },
      entreprise: null,
      dateSoumission: '2026-01-16T09:00:00Z',
      dejaRefuse: false,
    };

    function lister() {
      const fixture = TestBed.createComponent(SujetsAValider);
      fixture.detectChanges();
      http.expectOne('/api/sujets/a-valider').flush([ligne, { ...ligne, id: 8 }]);
      fixture.detectChanges();
      return { fixture, el: fixture.nativeElement as HTMLElement };
    }

    it('donne le nombre de sujets à comparer', () => {
      const { fixture, el } = lister();
      http.expectOne('/api/sujets/a-valider/proches').flush([{ sujetId: 7, nombre: 2 }]);
      fixture.detectChanges();
      const nombres = el.querySelectorAll('.a-comparer');
      expect(nombres).toHaveLength(1);
      expect(texte(nombres[0])).toContain('2 sujets à comparer');
    });

    it('garde la liste si la comparaison échoue', () => {
      const { fixture, el } = lister();
      http
        .expectOne('/api/sujets/a-valider/proches')
        .flush(null, { status: 500, statusText: 'Erreur' });
      fixture.detectChanges();
      expect(el.querySelectorAll('a.titre')).toHaveLength(2);
      expect(texte(el)).toContain('Vous pouvez quand même ouvrir et valider chaque sujet.');
    });
  });

  describe("dans l'aperçu de l'import", () => {
    function apercu(comparaison: { ligne: number; comparaison: Comparaison }[] | null) {
      const fixture = TestBed.createComponent(ImportSujetsDialog);
      fixture.detectChanges();
      const el = fixture.nativeElement as HTMLElement;
      const champ = el.querySelector<HTMLInputElement>('input[type=file]')!;
      Object.defineProperty(champ, 'files', { value: [new File(['PK'], 'sujets.xlsx')] });
      champ.dispatchEvent(new Event('change'));
      const sujet = {
        ligne: 2,
        titre: 'Serre connectée',
        encadrant: 'Ousmane Brahim',
        domaine: 'Énergie',
        nbEtudiants: 1,
        filieres: ['GL'],
        technologies: [],
      };
      http
        .expectOne((r) => r.url === '/api/sujets/import')
        .flush({ lignes: 1, importe: false, sujets: [sujet], erreurs: [], comparaison });
      fixture.detectChanges();
      expect(texte(el)).toContain('Importer et valider 1 sujet');
      return el;
    }

    it('range les sujets proches par ligne, sans lien qui ferait perdre le fichier', () => {
      const autre: SujetProche = { ...proche(1, 'MEME_FICHIER'), id: null, ligne: 5 };
      const el = apercu([
        {
          ligne: 2,
          comparaison: { ...RIEN, passes: groupe(1), fichier: { total: 1, sujets: [autre] } },
        },
      ]);
      expect(texte(el.querySelector('summary'))).toBe('Ligne 2 : Serre connectée');
      expect([...el.querySelectorAll('h4')].map(texte)).toEqual([
        'Années passées (1)',
        'Dans ce fichier (1)',
      ]);
      expect(texte(el)).toContain('Ligne 5 du fichier');
      expect(el.querySelector('a')).toBeNull();
    });

    it("le dit quand il n'y a rien à comparer, ou que la comparaison a échoué", () => {
      expect(texte(apercu([]))).toContain(`${AUCUN} ces sujets sont nouveaux.`);
      expect(texte(apercu(null))).toContain('Vous pouvez quand même importer ce fichier.');
    });
  });
});
