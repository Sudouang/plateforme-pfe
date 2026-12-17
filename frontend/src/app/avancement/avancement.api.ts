import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Où en est le livrable d'un jalon pour un projet, d'après sa dernière version. */
export type Etat = 'AUCUN' | 'EN_ATTENTE' | 'A_REVOIR' | 'VALIDE';

export interface JalonAvancement {
  id: number;
  nom: string;
  dateLimite: string;
  passe: boolean;
  projets: number;
  valides: number;
  deposes: number;
  /** Part des projets au livrable validé, arrondie ; null sans projet. */
  pourcentage: number | null;
  enRetard: number;
}

export interface EtatJalon {
  jalonId: number;
  etat: Etat;
  version: number | null;
  deposeLe: string | null;
  /** La dernière version est arrivée après la date limite. */
  deposeEnRetard: boolean;
  /** Date limite passée sans version validée. */
  enRetard: boolean;
}

export interface ProjetAvancement {
  id: number;
  titre: string;
  etudiants: string;
  encadrant: string;
  jalons: EtatJalon[];
  retards: number;
}

export interface AvancementFiliere {
  id: number;
  code: string;
  nom: string;
  jalons: JalonAvancement[];
  projets: ProjetAvancement[];
  projetsEnRetard: number;
}

export interface Avancement {
  annee: string;
  filieres: AvancementFiliere[];
}

@Injectable({ providedIn: 'root' })
export class AvancementApi {
  private readonly http = inject(HttpClient);

  avancement(): Observable<Avancement> {
    return this.http.get<Avancement>('/api/avancement');
  }
}
