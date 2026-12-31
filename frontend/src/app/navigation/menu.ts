import { Role } from '../core/auth/auth.service';

/** Une entrée de la barre latérale (US-63). */
export interface EntreeMenu {
  libelle: string;
  lien: string;
  /** Nom d'une icône Material Symbols, présente dans la police réduite (scripts/icones.json). */
  icone: string;
  /** Actif seulement sur ce chemin exact, pas sur ses sous-pages (« Mes sujets » ≠ « Sujets à valider »). */
  exact?: boolean;
}

/** Un groupe d'entrées sous un intitulé (ESPACE PFE, ADMINISTRATION…). */
export interface RubriqueMenu {
  titre: string;
  entrees: EntreeMenu[];
}

const TABLEAU: EntreeMenu = {
  libelle: 'Tableau de bord',
  lien: '/',
  icone: 'dashboard',
  exact: true,
};
const CATALOGUE: EntreeMenu = {
  libelle: 'Catalogue des sujets',
  lien: '/catalogue',
  icone: 'menu_book',
};
const MES_SUJETS: EntreeMenu = {
  libelle: 'Mes sujets',
  lien: '/sujets',
  icone: 'description',
  exact: true,
};
const JALONS: EntreeMenu = { libelle: 'Jalons', lien: '/jalons', icone: 'flag', exact: true };
const REUNIONS: EntreeMenu = { libelle: 'Réunions', lien: '/reunions', icone: 'event' };

/** Les étapes de la campagne gérées par filière : responsable et administrateur. */
const CAMPAGNE: RubriqueMenu = {
  titre: 'Campagne',
  entrees: [
    { libelle: 'Binômes', lien: '/regles-binome', icone: 'group' },
    { libelle: 'Vœux', lien: '/calendrier-voeux', icone: 'format_list_numbered' },
    { libelle: 'Affectation', lien: '/affectation', icone: 'assignment_turned_in' },
    { libelle: 'Projets repris', lien: '/projets-repris', icone: 'history' },
    { libelle: 'Jalons par filière', lien: '/jalons/filieres', icone: 'flag' },
  ],
};

/** Planification des soutenances par filière (sprint 6) : responsable et administrateur. */
const PERIODES: EntreeMenu = {
  libelle: 'Période et créneaux',
  lien: '/soutenances/periodes',
  icone: 'date_range',
};

/** Génération du planning des soutenances par filière (US-41) : responsable et administrateur. */
const PLANNING: EntreeMenu = {
  libelle: 'Planning',
  lien: '/soutenances/planning',
  icone: 'calendar_month',
};

/** Critères et pondérations de l'évaluation par filière (US-49) : responsable et administrateur. */
const GRILLE_EVALUATION: EntreeMenu = {
  libelle: "Grille d'évaluation",
  lien: '/evaluation/grille',
  icone: 'rate_review',
};

/** Avancement de la notation et notes finales (US-51) : responsable et administrateur. */
const RESULTATS: EntreeMenu = {
  libelle: 'Résultats',
  lien: '/evaluation/resultats',
  icone: 'done_all',
};

/** Ses propres disponibilités pour les jurys (US-40) : enseignant, responsable, encadrant externe. */
const DISPONIBILITES: EntreeMenu = {
  libelle: 'Mes disponibilités',
  lien: '/soutenances/disponibilites',
  icone: 'event_available',
};

/** Ses soutenances dans les plannings publiés (US-48) : tous les rôles sauf l'administrateur. */
const MES_SOUTENANCES: EntreeMenu = {
  libelle: 'Mes soutenances',
  lien: '/soutenances/mes-soutenances',
  icone: 'co_present',
};

const SOUTENANCES_JURE: RubriqueMenu = {
  titre: 'Soutenances',
  entrees: [MES_SOUTENANCES, DISPONIBILITES],
};

const PILOTAGE: RubriqueMenu = {
  titre: 'Pilotage',
  entrees: [
    { libelle: 'Avancement', lien: '/avancement', icone: 'trending_up' },
    { libelle: 'Statistiques', lien: '/statistiques', icone: 'bar_chart' },
  ],
};

const COMPTE: RubriqueMenu = {
  titre: 'Compte',
  entrees: [
    { libelle: 'Notifications', lien: '/notifications', icone: 'notifications' },
    { libelle: 'Mon profil', lien: '/profil', icone: 'person' },
  ],
};

/**
 * Menu de chaque rôle : seulement les pages qui existent, avec les mêmes accès que les gardes
 * des routes (app.routes.ts).
 */
export const MENUS: Record<Role, RubriqueMenu[]> = {
  ETUDIANT: [
    {
      titre: 'Espace PFE',
      entrees: [
        TABLEAU,
        CATALOGUE,
        { libelle: 'Mon binôme', lien: '/binome', icone: 'group' },
        { libelle: 'Mes vœux', lien: '/voeux', icone: 'format_list_numbered' },
        JALONS,
        REUNIONS,
      ],
    },
    { titre: 'Soutenances', entrees: [MES_SOUTENANCES] },
    COMPTE,
  ],
  ENSEIGNANT: [
    { titre: 'Espace PFE', entrees: [TABLEAU, CATALOGUE, MES_SUJETS, JALONS, REUNIONS] },
    SOUTENANCES_JURE,
    COMPTE,
  ],
  ENCADRANT_EXTERNE: [
    { titre: 'Espace PFE', entrees: [TABLEAU, MES_SUJETS, JALONS, REUNIONS] },
    SOUTENANCES_JURE,
    COMPTE,
  ],
  RESPONSABLE: [
    {
      titre: 'Espace PFE',
      entrees: [
        TABLEAU,
        CATALOGUE,
        MES_SUJETS,
        { libelle: 'Sujets à valider', lien: '/sujets/a-valider', icone: 'fact_check' },
        REUNIONS,
      ],
    },
    CAMPAGNE,
    {
      titre: 'Soutenances',
      entrees: [PERIODES, PLANNING, MES_SOUTENANCES, DISPONIBILITES, GRILLE_EVALUATION, RESULTATS],
    },
    PILOTAGE,
    COMPTE,
  ],
  ADMINISTRATEUR: [
    { titre: 'Espace PFE', entrees: [TABLEAU, CATALOGUE] },
    {
      titre: 'Administration',
      entrees: [
        { libelle: 'Départements et filières', lien: '/admin/structure', icone: 'account_tree' },
        { libelle: 'Comptes', lien: '/admin/comptes', icone: 'manage_accounts' },
        { libelle: 'Années universitaires', lien: '/admin/annees', icone: 'calendar_month' },
        { libelle: 'Salles', lien: '/admin/salles', icone: 'meeting_room' },
        { libelle: 'Sujets à comparer', lien: '/admin/sujets-a-comparer', icone: 'search' },
        { libelle: 'Journal', lien: '/admin/journal', icone: 'description' },
      ],
    },
    CAMPAGNE,
    { titre: 'Soutenances', entrees: [PERIODES, PLANNING, GRILLE_EVALUATION, RESULTATS] },
    PILOTAGE,
    COMPTE,
  ],
};

/**
 * La rubrique et l'entrée du menu qui correspondent à une adresse, pour le fil d'Ariane :
 * l'entrée au chemin le plus long qui la contient (« /jalons/filieres » avant « /jalons »).
 */
export function trouverDansMenu(
  role: Role,
  url: string,
): { rubrique: RubriqueMenu; entree: EntreeMenu } | null {
  const chemin = url.split(/[?#]/)[0];
  let meilleur: { rubrique: RubriqueMenu; entree: EntreeMenu } | null = null;
  for (const rubrique of MENUS[role]) {
    for (const entree of rubrique.entrees) {
      const correspond =
        entree.lien === '/'
          ? chemin === '/'
          : chemin === entree.lien || chemin.startsWith(entree.lien + '/');
      if (correspond && (!meilleur || entree.lien.length > meilleur.entree.lien.length)) {
        meilleur = { rubrique, entree };
      }
    }
  }
  return meilleur;
}

/** Les initiales affichées dans l'avatar (« Abdel Mahamat » → « AM »). */
export function initialesDe(u: { prenom: string; nom: string } | null): string {
  return u ? (u.prenom.charAt(0) + u.nom.charAt(0)).toUpperCase() : '';
}
