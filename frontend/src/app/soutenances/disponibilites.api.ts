import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Un jour de la grille : débuts de ses cases de 30 min (« HH:mm:ss ») et ceux qui sont cochés. */
export interface JourGrille {
  date: string;
  cases: string[];
  cochees: string[];
}

/** La grille de l'utilisateur connecté (US-40). */
export interface MesDisponibilites {
  annee: string;
  /** Encadrant externe : la saisie n'est pas obligatoire. */
  facultatif: boolean;
  pasMinutes: number;
  jours: JourGrille[];
  /** Plages saisies plus tôt qui ne recouvrent plus aucune case : conservées, sans effet. */
  plagesIgnorees: number;
}

export interface CaseCochee {
  date: string;
  debut: string;
}

/** Disponibilités pour les soutenances, chacun pour soi (US-40). */
@Injectable({ providedIn: 'root' })
export class DisponibilitesApi {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/soutenances/disponibilites';

  lire(): Observable<MesDisponibilites> {
    return this.http.get<MesDisponibilites>(this.url);
  }

  /** Remplace la saisie sur tous les jours de la grille par ces cases. */
  enregistrer(cases: CaseCochee[]): Observable<MesDisponibilites> {
    return this.http.put<MesDisponibilites>(this.url, { cases });
  }
}
