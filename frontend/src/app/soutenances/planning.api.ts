import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export type Algorithme = 'GLOUTON' | 'TIMEFOLD';

export const ALGORITHMES: Record<Algorithme, string> = {
  GLOUTON: 'glouton',
  TIMEFOLD: 'Timefold',
};
export type RoleJury = 'PRESIDENT' | 'RAPPORTEUR' | 'ENCADRANT' | 'EXAMINATEUR';

export const ROLES_JURY: Record<RoleJury, string> = {
  PRESIDENT: 'Président',
  RAPPORTEUR: 'Rapporteur',
  ENCADRANT: 'Encadrant',
  EXAMINATEUR: 'Examinateur',
};

export interface ProjetVue {
  sujet: string;
  etudiants: string[];
  encadrant: string;
  encadrantExterne: boolean;
}

export interface MembreVue {
  role: RoleJury;
  nom: string;
}

export interface SoutenanceVue {
  id: number;
  date: string;
  heureDebut: string;
  heureFin: string;
  salle: string;
  statut: 'BROUILLON' | 'PLANIFIEE';
  projet: ProjetVue;
  jury: MembreVue[];
  /** Créneau et salle, pour la grille de déplacement (US-44). */
  creneauId: number;
  salleId: number;
  /** Déplacée à la main depuis la génération (US-44). */
  deplacee: boolean;
}

/** Une ligne de la grille : un créneau de la période (US-44). */
export interface CreneauVue {
  id: number;
  date: string;
  heureDebut: string;
  heureFin: string;
}

/** Une colonne de la grille : une salle active, ou encore utilisée par le planning (US-44). */
export interface SalleVue {
  id: number;
  nom: string;
}

/** Le dernier déplacement manuel (US-44). */
export interface AjustementVue {
  auteur: string;
  date: string;
}

/** État d'une case pour la soutenance à déplacer, calculé par le serveur (US-44). */
export interface PlaceSalle {
  salleId: number;
  nom: string;
  possible: boolean;
  /** La place actuelle : la reposer ne fait rien. */
  actuelle: boolean;
  /** Pourquoi la case est refusée ; null si elle est possible. */
  raison: string | null;
}

export interface PlaceCreneau {
  creneauId: number;
  date: string;
  heureDebut: string;
  heureFin: string;
  salles: PlaceSalle[];
}

export interface Places {
  version: number;
  soutenanceId: number;
  creneaux: PlaceCreneau[];
}

/** Fin des messages du serveur qui demandent de relire le planning (version dépassée, planning disparu). */
export const A_RECHARGER = 'la page va se recharger.';

/** Cause principale d'une soutenance non placée (US-43) ; les quatre premières sont démontrées. */
export type CauseNonPlacement =
  | 'ENCADRANT_INDISPONIBLE'
  | 'ENCADRANT_PRIS_AILLEURS'
  | 'SALLES_PRISES_AILLEURS'
  | 'JURES_INSUFFISANTS'
  | 'CONCURRENCE'
  | 'PLACE_ENCORE_LIBRE';

/** Ce qui arrête une soutenance non placée sur un créneau de la période (US-43). */
export type Blocage =
  | 'ENCADRANT_INDISPONIBLE'
  | 'ENCADRANT_PRIS_AILLEURS'
  | 'SALLES_PRISES_AILLEURS'
  | 'JURES_INSUFFISANTS'
  | 'ENCADRANT_PRIS_BROUILLON'
  | 'SALLES_PRISES_BROUILLON'
  | 'JURES_PRIS_BROUILLON'
  | 'LIBRE';

export interface CreneauxBloques {
  blocage: Blocage;
  creneaux: number;
}

export interface NonPlaceeVue {
  projet: ProjetVue;
  /** Le constat en toutes lettres : ce qui bloque, qui est concerné, et la répartition des créneaux. */
  motif: string;
  /** null pour un planning généré avant l'US-43 : seul le motif s'affiche. */
  cause: CauseNonPlacement | null;
  /** Blocage le plus fréquent, hors créneaux libres : il guide « que faire ». */
  blocagePrincipal: Blocage | null;
  /** Créneaux de la période par blocage, du plus fréquent au moins fréquent. */
  repartition: CreneauxBloques[];
  /** L'utilisateur connecté encadre ce projet : il peut saisir lui-même ses disponibilités. */
  vousEtesEncadrant: boolean;
}

/**
 * Contraintes souples C-07 à C-10 (US-42), avant pondération, et leur total pondéré : plus il est
 * bas, mieux c'est. Absente pour un planning généré avant l'US-42.
 */
export interface Qualite {
  equilibre: number;
  trous: number;
  specialite: number;
  salles: number;
  total: number;
}

export interface PlanningVue {
  algorithme: Algorithme;
  decideur: string;
  dateGeneration: string;
  /** Durée de toute la génération : lecture, calcul et enregistrement. */
  dureeMs: number;
  qualite: Qualite | null;
  /** La liste des jurés autorisés a changé depuis la génération (US-75). */
  aRegenerer: boolean;
  soutenances: SoutenanceVue[];
  nonPlacees: NonPlaceeVue[];
  /** Identifiant et version, à renvoyer avec un déplacement (US-44). */
  id: number;
  version: number;
  /** Déplacements faits à la main depuis la génération, et le plus récent (US-44). */
  ajustements: number;
  dernierAjustement: AjustementVue | null;
  /** Créneaux de la période et salles : lignes et colonnes de la grille (US-44). */
  creneaux: CreneauVue[];
  salles: SalleVue[];
}

export interface PlanningFiliere {
  filiereId: number;
  code: string;
  nom: string;
  /** Créneaux de la période de la filière (0 si elle n'est pas définie). */
  creneaux: number;
  /** Projets à soutenir, sans les projets abandonnés. */
  projets: number;
  /**
   * Jurés de la liste enregistrée, actifs ou non ; null tant qu'elle n'est pas enregistrée : la
   * génération est alors refusée (US-75).
   */
  juresAutorises: number | null;
  planning: PlanningVue | null;
}

export interface Plannings {
  annee: string;
  sallesActives: number;
  filieres: PlanningFiliere[];
  /** Un calcul est en cours, pour une filière quelconque de l'INSTA (un seul à la fois). */
  calculEnCours: boolean;
  /** Code de la filière en cours de calcul, si elle fait partie du périmètre de l'appelant. */
  filiereEnCalcul: string | null;
}

/** Planning des soutenances par filière (US-41, US-42), et son ajustement à la main (US-44). */
@Injectable({ providedIn: 'root' })
export class PlanningApi {
  private readonly http = inject(HttpClient);

  lister(): Observable<Plannings> {
    return this.http.get<Plannings>('/api/plannings');
  }

  /** remplacer : confirmation explicite quand la filière a déjà un planning brouillon. */
  generer(
    filiereId: number,
    algorithme: Algorithme,
    remplacer: boolean,
  ): Observable<PlanningFiliere> {
    return this.http.post<PlanningFiliere>('/api/plannings/generer', {
      filiereId,
      algorithme,
      remplacer,
    });
  }

  /** État de chaque case de la grille pour déplacer cette soutenance (US-44). */
  places(planningId: number, soutenanceId: number): Observable<Places> {
    return this.http.get<Places>(`/api/plannings/${planningId}/soutenances/${soutenanceId}/places`);
  }

  /** Déplace la soutenance, jury conservé ; le serveur refuse ce qui viole une contrainte dure. */
  deplacer(
    planningId: number,
    soutenanceId: number,
    creneauId: number,
    salleId: number,
    version: number,
  ): Observable<PlanningFiliere> {
    return this.http.put<PlanningFiliere>(
      `/api/plannings/${planningId}/soutenances/${soutenanceId}/place`,
      { creneauId, salleId, version },
    );
  }
}
