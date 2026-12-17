import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Bornes de la saisie d'une réunion (US-30), les mêmes que celles du serveur. */
export const RESUME_MAX = 4000;
export const LIBELLE_MAX = 300;
export const TACHES_MAX = 20;

/** Une tâche décidée en réunion ; « enRetard » : à faire et échéance passée. */
export interface TacheVue {
  id: number;
  libelle: string;
  echeance: string | null;
  faite: boolean;
  faitePar: string | null;
  faiteLe: string | null;
  enRetard: boolean;
}

export interface ReunionVue {
  id: number;
  date: string;
  resume: string;
  creePar: string;
  creeLe: string;
  modifieLe: string | null;
  taches: TacheVue[];
}

export interface ProjetReunions {
  id: number;
  titre: string;
  filiere: string;
  etudiants: string;
  encadrant: string;
  /** La plus récente d'abord. */
  reunions: ReunionVue[];
}

export interface MesReunions {
  annee: string;
  debutAnnee: string;
  finAnnee: string;
  projets: ProjetReunions[];
}

/** Une tâche saisie : « id » nul pour une nouvelle, celui d'une tâche existante pour la garder. */
export interface LigneTache {
  id: number | null;
  libelle: string;
  echeance: string | null;
}

export interface DemandeReunion {
  date: string;
  resume: string;
  taches: LigneTache[];
}

@Injectable({ providedIn: 'root' })
export class ReunionsApi {
  private readonly http = inject(HttpClient);

  mesReunions(): Observable<MesReunions> {
    return this.http.get<MesReunions>('/api/reunions');
  }

  consigner(projetId: number, demande: DemandeReunion): Observable<ReunionVue> {
    return this.http.post<ReunionVue>(`/api/reunions/projets/${projetId}`, demande);
  }

  corriger(reunionId: number, demande: DemandeReunion): Observable<ReunionVue> {
    return this.http.put<ReunionVue>(`/api/reunions/${reunionId}`, demande);
  }

  supprimer(reunionId: number): Observable<void> {
    return this.http.delete<void>(`/api/reunions/${reunionId}`);
  }

  marquer(tacheId: number, faite: boolean): Observable<TacheVue> {
    return this.http.put<TacheVue>(`/api/reunions/taches/${tacheId}`, { faite });
  }
}
