import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export type Algorithme = 'GLOUTON';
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

export interface PlanningVue {
  algorithme: Algorithme;
  decideur: string;
  dateGeneration: string;
  dureeMs: number;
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
  planning: PlanningVue | null;
}

export interface Plannings {
  annee: string;
  sallesActives: number;
  filieres: PlanningFiliere[];
}

/** Planning des soutenances par filière (US-41). */
@Injectable({ providedIn: 'root' })
export class PlanningApi {
  private readonly http = inject(HttpClient);

  lister(): Observable<Plannings> {
    return this.http.get<Plannings>('/api/plannings');
  }

  /** remplacer : confirmation explicite quand la filière a déjà un planning brouillon. */
  generer(filiereId: number, remplacer: boolean): Observable<PlanningFiliere> {
    return this.http.post<PlanningFiliere>('/api/plannings/generer', {
      filiereId,
      algorithme: 'GLOUTON',
      remplacer,
    });
  }
}
