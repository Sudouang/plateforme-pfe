import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface Salle {
  id: number;
  nom: string;
  capacite: number;
  equipement: string | null;
  actif: boolean;
}

export interface DemandeSalle {
  nom: string;
  capacite: number;
  equipement: string | null;
}

/** Appels de l'API des salles de soutenance (US-38). */
@Injectable({ providedIn: 'root' })
export class SallesApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/admin/salles';

  lister(): Observable<Salle[]> {
    return this.http.get<Salle[]>(this.base);
  }

  creer(d: DemandeSalle): Observable<Salle> {
    return this.http.post<Salle>(this.base, d);
  }

  modifier(id: number, d: DemandeSalle): Observable<Salle> {
    return this.http.put<Salle>(`${this.base}/${id}`, d);
  }

  activer(id: number, actif: boolean): Observable<Salle> {
    return this.http.patch<Salle>(`${this.base}/${id}/activation`, { actif });
  }
}
