import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Un groupe classe au plus cinq sujets (BF-07). */
export const MAX_VOEUX = 5;

export interface SujetVoeu {
  id: number;
  titre: string;
  domaine: string;
  nbEtudiants: number;
  encadrant: string;
  entreprise: string | null;
}

export interface Voeu {
  rang: number;
  sujet: SujetVoeu;
}

/** Vœux du groupe de l'étudiant connecté (US-22). */
export interface MesVoeux {
  annee: string;
  filiere: string;
  /** Dernier jour où les vœux sont modifiables ; null tant que le responsable ne l'a pas fixé. */
  dateLimite: string | null;
  ouverts: boolean;
  taille: number;
  /** L'autre membre du binôme, s'il y en a un. */
  camarade: string | null;
  /** Version de la liste vue, à renvoyer à l'enregistrement ; null sans vœu. */
  version: number | null;
  voeux: Voeu[];
  modifiePar: string | null;
  modifieLe: string | null;
  /** Sujets que le groupe peut classer : de sa filière et de sa taille. */
  proposables: SujetVoeu[];
  /** Le sujet du projet du groupe, une fois l'affectation publiée (US-24). */
  sujetAffecte: SujetVoeu | null;
  /** Année du projet que le groupe reprend (US-80) : il n'a alors pas de vœux à classer. */
  reprisDe?: string | null;
  /** Année où l'étudiant a soutenu, s'il n'est pas réinscrit cette année (US-80) ; sinon null. */
  dejaSoutenu?: string | null;
}

/** Date limite d'une filière, vue par son responsable ou l'administrateur. */
export interface CalendrierFiliere {
  filiereId: number;
  code: string;
  nom: string;
  dateLimite: string | null;
  decideur: string | null;
  dateDecision: string | null;
  ouverts: boolean;
  groupesAvecVoeux: number;
}

export interface Calendriers {
  annee: string;
  finAnnee: string;
  filieres: CalendrierFiliere[];
}

@Injectable({ providedIn: 'root' })
export class VoeuxApi {
  private readonly http = inject(HttpClient);

  etat(): Observable<MesVoeux> {
    return this.http.get<MesVoeux>('/api/voeux');
  }

  enregistrer(version: number | null, sujets: number[]): Observable<MesVoeux> {
    return this.http.put<MesVoeux>('/api/voeux', { version, sujets });
  }

  calendriers(): Observable<Calendriers> {
    return this.http.get<Calendriers>('/api/calendrier-voeux');
  }

  fixer(filiereId: number, dateLimite: string): Observable<CalendrierFiliere> {
    return this.http.put<CalendrierFiliere>(`/api/calendrier-voeux/${filiereId}`, { dateLimite });
  }
}
