import { Type } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { Annee } from '../../core/annee/annee-active.service';
import { ActiverAnneeDialog, DonneesActiverAnnee } from './activer-annee-dialog';
import { ControleAnnee } from './annees.api';
import { ArchiverAnneeDialog } from './archiver-annee-dialog';

const annee = (id: number, libelle: string, active = false): Annee => ({
  id,
  libelle,
  dateDebut: `${libelle.slice(0, 4)}-10-01`,
  dateFin: `${libelle.slice(5)}-07-31`,
  active,
});

const controle = (surcharge: Partial<ControleAnnee> = {}): ControleAnnee => ({
  annee: '2025-2026',
  conditions: [],
  blocages: [],
  avertissements: [],
  liste: 's4',
  ...surcharge,
});

const NON_PUBLIE = {
  titre: "1 résultat validé n'est pas publié",
  conseil: 'Rendez 2025-2026 active, demandez au responsable de publier les résultats.',
  elements: ['« Annuaire », RT'],
};
const EN_ATTENTE = {
  titre: '1 sujet attend une décision',
  conseil: "Après l'archivage, plus aucune décision ne sera possible.",
  elements: ['« Drone »'],
};

describe("Dialogues de l'année (US-54)", () => {
  let http: HttpTestingController;
  const fermer = vi.fn();

  function creer<T>(composant: Type<T>, data: unknown): ComponentFixture<T> {
    fermer.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MAT_DIALOG_DATA, useValue: data },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(composant);
    fixture.detectChanges();
    return fixture;
  }

  const racine = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const texte = (f: ComponentFixture<unknown>) =>
    (racine(f).textContent ?? '').replace(/\s+/g, ' ').trim();
  const confirmer = (f: ComponentFixture<unknown>) =>
    racine(f).querySelector<HTMLButtonElement>('.confirmer');

  afterEach(() => http.verify());

  describe('ArchiverAnneeDialog', () => {
    const ADRESSE = '/api/admin/annees/1';

    function ouvrir(c: ControleAnnee) {
      const f = creer(ArchiverAnneeDialog, annee(1, '2025-2026'));
      expect(racine(f).querySelector('app-chargement')).not.toBeNull();
      http.expectOne(`${ADRESSE}/controle`).flush(c);
      f.detectChanges();
      return f;
    }

    function recopier(f: ComponentFixture<unknown>, valeur: string) {
      const champ = racine(f).querySelector<HTMLInputElement>('input[name=libelle]')!;
      champ.value = valeur;
      champ.dispatchEvent(new Event('input'));
      f.detectChanges();
    }

    it('dit que c’est définitif, nomme ce qui reste et attend le libellé recopié', () => {
      const f = ouvrir(controle({ avertissements: [EN_ATTENTE] }));
      expect(texte(f)).toContain("L'archivage est définitif.");
      expect(texte(f)).toContain('1 sujet attend une décision');
      expect(texte(f)).toContain('« Drone »');
      expect(confirmer(f)!.disabled).toBe(true);

      recopier(f, '2024-2025');
      expect(confirmer(f)!.disabled).toBe(true);
      racine(f).querySelector('form')!.dispatchEvent(new Event('submit'));
      http.expectNone(`${ADRESSE}/archivage`);

      recopier(f, ' 2025-2026 ');
      expect(confirmer(f)!.disabled).toBe(false);
      racine(f).querySelector('form')!.dispatchEvent(new Event('submit'));
      const req = http.expectOne({ method: 'POST', url: `${ADRESSE}/archivage` });
      expect(req.request.body).toEqual({ libelle: '2025-2026', liste: 's4' });
      req.flush(annee(1, '2025-2026'));
      expect(fermer).toHaveBeenCalledWith(annee(1, '2025-2026'));
    });

    it('relit le contrôle quand la liste a changé, pour confirmer la nouvelle', () => {
      const f = ouvrir(controle());
      expect(texte(f)).toContain('Rien ne reste à finir dans cette année.');
      recopier(f, '2025-2026');
      racine(f).querySelector('form')!.dispatchEvent(new Event('submit'));
      http
        .expectOne(`${ADRESSE}/archivage`)
        .flush({ detail: 'La situation a changé.' }, { status: 409, statusText: 'Conflict' });
      http
        .expectOne(`${ADRESSE}/controle`)
        .flush(controle({ liste: 's4,s9', avertissements: [EN_ATTENTE] }));
      f.detectChanges();
      const alerte = racine(f).querySelector('[role=alert]');
      expect(alerte?.textContent).toContain('a changé');
      expect(document.activeElement).toBe(alerte);
      expect(racine(f).querySelector<HTMLInputElement>('input[name=libelle]')!.value).toBe('');
      expect(confirmer(f)!.disabled).toBe(true);
      expect(texte(f)).toContain('« Drone »');
      expect(fermer).not.toHaveBeenCalled();
    });

    it('garde le libellé recopié après une panne', () => {
      const f = ouvrir(controle());
      recopier(f, '2025-2026');
      racine(f).querySelector('form')!.dispatchEvent(new Event('submit'));
      http.expectOne(`${ADRESSE}/archivage`).flush(null, { status: 500, statusText: 'Erreur' });
      http.expectOne(`${ADRESSE}/controle`).flush(controle());
      f.detectChanges();
      expect(racine(f).querySelector('[role=alert]')).not.toBeNull();
      expect(confirmer(f)!.disabled).toBe(false);
    });

    it('explique ce qui bloque, sans champ ni bouton pour archiver', () => {
      const f = ouvrir(
        controle({
          conditions: ["L'année 2025-2026 est active : rendez d'abord une autre année active."],
          blocages: [NON_PUBLIE],
          avertissements: [EN_ATTENTE],
        }),
      );
      expect(texte(f)).toContain('ne peut pas encore être archivée');
      expect(texte(f)).toContain("rendez d'abord une autre année active");
      expect(texte(f)).toContain(NON_PUBLIE.conseil);
      expect(texte(f)).toContain('À vérifier aussi');
      expect(racine(f).querySelector('input')).toBeNull();
      expect(confirmer(f)).toBeNull();
      expect(texte(f)).toContain('Fermer');
    });

    it("affiche l'erreur si le contrôle ne se lit pas", () => {
      const f = creer(ArchiverAnneeDialog, annee(1, '2025-2026'));
      http
        .expectOne(`${ADRESSE}/controle`)
        .flush({ detail: 'Déjà archivée.' }, { status: 409, statusText: 'Conflict' });
      f.detectChanges();
      expect(racine(f).querySelector('[role=alert]')?.textContent).toContain('Déjà archivée.');
      expect(confirmer(f)).toBeNull();
    });
  });

  describe('ActiverAnneeDialog', () => {
    const donnees: DonneesActiverAnnee = {
      nouvelle: annee(2, '2026-2027'),
      actuelle: annee(1, '2025-2026', true),
    };
    const CONTROLE = '/api/admin/annees/1/controle';

    it("nomme ce qui reste à finir dans l'année quittée sans rien bloquer", () => {
      const f = creer(ActiverAnneeDialog, donnees);
      expect(confirmer(f)!.disabled).toBe(true);
      http
        .expectOne(CONTROLE)
        .flush(controle({ blocages: [NON_PUBLIE], avertissements: [EN_ATTENTE] }));
      f.detectChanges();
      expect(texte(f)).toContain('2025-2026 ne le sera plus');
      expect(texte(f)).toContain(
        'Les sujets en attente, les plannings, les notes et les résultats',
      );
      expect(texte(f)).toContain('À finir dans 2025-2026');
      expect(texte(f)).toContain(NON_PUBLIE.titre);
      expect(texte(f)).toContain(EN_ATTENTE.titre);
      expect(confirmer(f)!.disabled).toBe(false);
    });

    it('le dit aussi quand tout est fini', () => {
      const f = creer(ActiverAnneeDialog, donnees);
      http.expectOne(CONTROLE).flush(controle());
      f.detectChanges();
      expect(texte(f)).toContain('Rien ne reste à finir dans 2025-2026.');
    });

    it('reste possible si la vérification échoue, en le disant', () => {
      const f = creer(ActiverAnneeDialog, donnees);
      http.expectOne(CONTROLE).flush({ detail: 'Panne.' }, { status: 500, statusText: 'Erreur' });
      f.detectChanges();
      expect(racine(f).querySelector('[role=alert]')?.textContent).toContain(
        "n'a pas pu être vérifié",
      );
      expect(confirmer(f)!.disabled).toBe(false);
    });

    it("ne contrôle rien quand aucune année n'est active", () => {
      const f = creer(ActiverAnneeDialog, { ...donnees, actuelle: null });
      expect(texte(f)).toContain('Rendre 2026-2027 active ?');
      expect(confirmer(f)!.disabled).toBe(false);
    });
  });
});
