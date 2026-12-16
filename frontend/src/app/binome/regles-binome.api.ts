import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Binômes permis ou non dans une filière pour l'année active (US-20). */
export interface RegleFiliere {
  filiereId: number;
  code: string;
  nom: string;
  binomesAutorises: boolean;
  /** Qui a interdit les binômes, et quand ; null quand ils sont autorisés. */
  decideur: string | null;
  dateDecision: string | null;
  binomesFormes: number;
  invitationsEnAttente: number;
}

export interface Regles {
  annee: string;
  filieres: RegleFiliere[];
}

@Injectable({ providedIn: 'root' })
export class ReglesBinomeApi {
  private readonly http = inject(HttpClient);

  regles(): Observable<Regles> {
    return this.http.get<Regles>('/api/regles-binome');
  }

  definir(filiereId: number, binomesAutorises: boolean): Observable<RegleFiliere> {
    return this.http.put<RegleFiliere>(`/api/regles-binome/${filiereId}`, { binomesAutorises });
  }
}
