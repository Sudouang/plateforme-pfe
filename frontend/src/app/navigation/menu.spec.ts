import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, CanActivateFn, RouterStateSnapshot } from '@angular/router';
import { routes } from '../app.routes';
import { Role } from '../core/auth/auth.service';
import { initialesDe, MENUS, trouverDansMenu } from './menu';

const ROLES: Role[] = [
  'ETUDIANT',
  'ENSEIGNANT',
  'RESPONSABLE',
  'ADMINISTRATEUR',
  'ENCADRANT_EXTERNE',
];

function connecter(role: Role): void {
  sessionStorage.setItem(
    'pfe.session',
    JSON.stringify({
      jeton: 'jeton',
      expiration: new Date(Date.now() + 3_600_000).toISOString(),
      utilisateur: { id: 1, nom: 'Mahamat', prenom: 'Abdel', email: 'a@insta.td', role },
    }),
  );
}

function libelles(role: Role): string[] {
  return MENUS[role].flatMap((r) => r.entrees.map((e) => e.libelle));
}

describe('Menu de la barre latérale', () => {
  afterEach(() => sessionStorage.clear());

  it("donne à l'étudiant son espace, ses soutenances et son compte", () => {
    expect(MENUS.ETUDIANT.map((r) => r.titre)).toEqual(['Espace PFE', 'Soutenances', 'Compte']);
    expect(libelles('ETUDIANT')).toEqual([
      'Tableau de bord',
      'Catalogue des sujets',
      'Mon binôme',
      'Mes vœux',
      'Jalons',
      'Réunions',
      'Mes soutenances',
      'Notifications',
      'Mon profil',
    ]);
  });

  it("donne à l'encadrant externe ses sujets, sans le catalogue", () => {
    expect(libelles('ENCADRANT_EXTERNE')).toEqual([
      'Tableau de bord',
      'Mes sujets',
      'Jalons',
      'Réunions',
      'Mes soutenances',
      'Mes disponibilités',
      'Notifications',
      'Mon profil',
    ]);
  });

  it('range les pages du responsable en espace, campagne, soutenances, pilotage et compte', () => {
    expect(MENUS.RESPONSABLE.map((r) => r.titre)).toEqual([
      'Espace PFE',
      'Campagne',
      'Soutenances',
      'Pilotage',
      'Compte',
    ]);
    expect(libelles('RESPONSABLE')).toContain('Sujets à valider');
    expect(libelles('RESPONSABLE')).toContain('Statistiques');
    // US-39 : la période des soutenances, pour le responsable et l'administrateur seulement.
    expect(libelles('RESPONSABLE')).toContain('Période et créneaux');
    expect(libelles('ADMINISTRATEUR')).toContain('Période et créneaux');
    expect(libelles('ENSEIGNANT')).not.toContain('Période et créneaux');
    // US-41 : la génération du planning, pour les mêmes rôles.
    expect(libelles('RESPONSABLE')).toContain('Planning');
    expect(libelles('ADMINISTRATEUR')).toContain('Planning');
    expect(libelles('ENSEIGNANT')).not.toContain('Planning');
  });

  it("donne « Grille d'évaluation » au responsable et à l'administrateur (US-49)", () => {
    for (const role of ROLES) {
      expect(libelles(role).includes("Grille d'évaluation")).toBe(
        role === 'RESPONSABLE' || role === 'ADMINISTRATEUR',
      );
    }
  });

  it('donne « Mes disponibilités » à ceux qui peuvent siéger dans un jury (US-40)', () => {
    for (const role of ['ENSEIGNANT', 'RESPONSABLE', 'ENCADRANT_EXTERNE'] as const) {
      expect(libelles(role)).toContain('Mes disponibilités');
    }
    expect(libelles('ETUDIANT')).not.toContain('Mes disponibilités');
    expect(libelles('ADMINISTRATEUR')).not.toContain('Mes disponibilités');
    expect(MENUS.ENSEIGNANT.map((r) => r.titre)).toEqual(['Espace PFE', 'Soutenances', 'Compte']);
  });

  it('donne « Mes soutenances » à tous sauf l’administrateur (US-48)', () => {
    for (const role of ['ETUDIANT', 'ENSEIGNANT', 'RESPONSABLE', 'ENCADRANT_EXTERNE'] as const) {
      expect(libelles(role)).toContain('Mes soutenances');
    }
    expect(libelles('ADMINISTRATEUR')).not.toContain('Mes soutenances');
    expect(trouverDansMenu('ETUDIANT', '/soutenances/mes-soutenances')?.rubrique.titre).toBe(
      'Soutenances',
    );
  });

  it("réserve la rubrique Administration à l'administrateur", () => {
    for (const role of ROLES) {
      expect(MENUS[role].some((r) => r.titre === 'Administration')).toBe(role === 'ADMINISTRATEUR');
    }
    expect(libelles('ADMINISTRATEUR')).not.toContain('Mes sujets');
    // US-55 : le journal n'est proposé à personne d'autre.
    for (const role of ROLES) {
      expect(libelles(role).includes('Journal')).toBe(role === 'ADMINISTRATEUR');
    }
  });

  it('ne propose à chaque rôle que des pages que ses gardes laissent ouvrir', () => {
    for (const role of ROLES) {
      connecter(role);
      TestBed.resetTestingModule();
      TestBed.configureTestingModule({ providers: [provideHttpClient()] });
      for (const entree of MENUS[role].flatMap((r) => r.entrees)) {
        const route = routes.find((r) => r.path === entree.lien.slice(1));
        expect(route, `${role} → ${entree.lien}`).toBeDefined();
        for (const garde of (route?.canActivate ?? []) as CanActivateFn[]) {
          const resultat = TestBed.runInInjectionContext(() =>
            garde({} as ActivatedRouteSnapshot, { url: entree.lien } as RouterStateSnapshot),
          );
          expect(resultat, `${role} → ${entree.lien}`).toBe(true);
        }
      }
    }
  });

  it("retrouve l'entrée la plus précise d'une adresse", () => {
    expect(trouverDansMenu('RESPONSABLE', '/jalons/filieres')?.entree.libelle).toBe(
      'Jalons par filière',
    );
    expect(trouverDansMenu('RESPONSABLE', '/sujets/a-valider')?.entree.libelle).toBe(
      'Sujets à valider',
    );
    expect(trouverDansMenu('ENSEIGNANT', '/sujets/nouveau')?.entree.libelle).toBe('Mes sujets');
    expect(trouverDansMenu('ETUDIANT', '/catalogue?domaine=web')?.rubrique.titre).toBe(
      'Espace PFE',
    );
    expect(trouverDansMenu('ETUDIANT', '/')?.entree.libelle).toBe('Tableau de bord');
    expect(trouverDansMenu('ETUDIANT', '/sujets/4')).toBeNull();
  });

  it("calcule les initiales de l'avatar", () => {
    expect(initialesDe({ prenom: 'abdel', nom: 'Mahamat' })).toBe('AM');
    expect(initialesDe(null)).toBe('');
  });
});
