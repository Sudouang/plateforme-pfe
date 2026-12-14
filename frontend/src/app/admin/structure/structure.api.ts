import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export type Niveau = 'LICENCE' | 'MASTER' | 'INGENIEUR';

export const LIBELLES_NIVEAUX: Record<Niveau, string> = {
  LICENCE: 'Licence',
  MASTER: 'Master',
  INGENIEUR: 'Ingénieur',
};

export interface Departement {
  id: number;
  code: string;
  nom: string;
  actif: boolean;
  nombreFilieres: number;
}

export interface Personne {
  id: number;
  nom: string;
  prenom: string;
  email: string;
}

export interface Filiere {
  id: number;
  code: string;
  nom: string;
  niveau: Niveau;
  departementId: number;
  departementNom: string;
  responsable: Personne | null;
  actif: boolean;
}

export interface DemandeDepartement {
  code: string;
  nom: string;
}

export interface DemandeFiliere {
  code: string;
  nom: string;
  niveau: Niveau;
  departementId: number;
  responsableId: number | null;
}

/** Appels de l'API d'administration des départements et filières (US-10). */
@Injectable({ providedIn: 'root' })
export class StructureApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/admin';

  departements(): Observable<Departement[]> {
    return this.http.get<Departement[]>(`${this.base}/departements`);
  }

  creerDepartement(d: DemandeDepartement): Observable<Departement> {
    return this.http.post<Departement>(`${this.base}/departements`, d);
  }

  modifierDepartement(id: number, d: DemandeDepartement): Observable<Departement> {
    return this.http.put<Departement>(`${this.base}/departements/${id}`, d);
  }

  activerDepartement(id: number, actif: boolean): Observable<Departement> {
    return this.http.patch<Departement>(`${this.base}/departements/${id}/activation`, { actif });
  }

  filieres(departementId?: number | null): Observable<Filiere[]> {
    const params = departementId ? new HttpParams().set('departementId', departementId) : undefined;
    return this.http.get<Filiere[]>(`${this.base}/filieres`, { params });
  }

  creerFiliere(f: DemandeFiliere): Observable<Filiere> {
    return this.http.post<Filiere>(`${this.base}/filieres`, f);
  }

  modifierFiliere(id: number, f: DemandeFiliere): Observable<Filiere> {
    return this.http.put<Filiere>(`${this.base}/filieres/${id}`, f);
  }

  activerFiliere(id: number, actif: boolean): Observable<Filiere> {
    return this.http.patch<Filiere>(`${this.base}/filieres/${id}/activation`, { actif });
  }

  responsablesPossibles(): Observable<Personne[]> {
    return this.http.get<Personne[]>(`${this.base}/responsables-possibles`);
  }
}
