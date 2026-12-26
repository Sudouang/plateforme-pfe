import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Un enseignant ou un responsable, candidat juré d'une filière (US-75). */
export interface JureVue {
  id: number;
  nom: string;
  /** Son département, ou null s'il n'a pas de profil enseignant. */
  departement: string | null;
  /** Il appartient au département de la filière : coché dans la proposition. */
  duDepartement: boolean;
  /** Il encadre un projet de la filière : il siège d'office dans ce jury, même hors liste. */
  encadreUnProjet: boolean;
  /** Compte actif d'enseignant ou de responsable ; sinon gardé dans la liste mais ignoré. */
  actif: boolean;
  /** Coché : dans la liste enregistrée, ou dans la proposition si elle ne l'est pas encore. */
  autorise: boolean;
}

export interface JuresFiliere {
  filiereId: number;
  code: string;
  nom: string;
  /** Département de la filière. */
  departement: string;
  /** Sinon, `jures` est une proposition et la génération du planning est refusée. */
  enregistree: boolean;
  dateModification: string | null;
  auteur: string | null;
  /** Un projet de la filière a un encadrant externe : il faut alors 3 jurés. */
  encadrantExterne: boolean;
  /** Nombre de jurés actifs exigé pour enregistrer. */
  minimum: number;
  jures: JureVue[];
}

/** Jurés autorisés d'une filière (US-75, H-21 : choix provisoire, à confirmer par l'INSTA). */
@Injectable({ providedIn: 'root' })
export class JuresApi {
  private readonly http = inject(HttpClient);

  lire(filiereId: number): Observable<JuresFiliere> {
    return this.http.get<JuresFiliere>(`/api/plannings/filieres/${filiereId}/jures`);
  }

  /** Remplace la liste par les jurés cochés. */
  enregistrer(filiereId: number, jures: number[]): Observable<JuresFiliere> {
    return this.http.put<JuresFiliere>(`/api/plannings/filieres/${filiereId}/jures`, { jures });
  }
}
