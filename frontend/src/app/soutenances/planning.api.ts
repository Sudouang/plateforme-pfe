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
}

export interface NonPlaceeVue {
  projet: ProjetVue;
  motif: string;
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

/** Planning des soutenances par filière (US-41, US-42). */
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
}
