import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { Annee } from '../../core/annee/annee-active.service';

export interface DemandeAnnee {
  libelle: string;
  dateDebut: string;
  dateFin: string;
}

/** Appels de l'API des années universitaires (US-13). */
@Injectable({ providedIn: 'root' })
export class AnneesApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/admin/annees';

  lister(): Observable<Annee[]> {
    return this.http.get<Annee[]>(this.base);
  }

  creer(d: DemandeAnnee): Observable<Annee> {
    return this.http.post<Annee>(this.base, d);
  }

  modifier(id: number, d: DemandeAnnee): Observable<Annee> {
    return this.http.put<Annee>(`${this.base}/${id}`, d);
  }

  activer(id: number): Observable<Annee> {
    return this.http.post<Annee>(`${this.base}/${id}/activation`, null);
  }
}
