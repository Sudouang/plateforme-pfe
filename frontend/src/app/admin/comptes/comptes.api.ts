import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { Role } from '../../core/auth/auth.service';

export interface Compte {
  id: number;
  nom: string;
  prenom: string;
  email: string;
  role: Role;
  actif: boolean;
  dateCreation: string;
  matricule: string | null;
  filiereId: number | null;
  filiereNom: string | null;
  grade: string | null;
  departementId: number | null;
  departementNom: string | null;
  capaciteEncadrement: number | null;
}

export interface DemandeCompte {
  nom: string;
  prenom: string;
  email: string;
  role: Role;
  matricule: string | null;
  filiereId: number | null;
  grade: string | null;
  departementId: number | null;
  capaciteEncadrement: number | null;
}

export interface PageComptes {
  contenu: Compte[];
  total: number;
  page: number;
  taille: number;
}

export interface CriteresComptes {
  role: Role | null;
  actif: boolean | null;
  recherche: string;
  page: number;
  taille: number;
}

/** Appels de l'API de gestion des comptes (US-11). */
@Injectable({ providedIn: 'root' })
export class ComptesApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/admin/utilisateurs';

  rechercher(c: CriteresComptes): Observable<PageComptes> {
    let params = new HttpParams().set('page', c.page).set('taille', c.taille);
    if (c.role) {
      params = params.set('role', c.role);
    }
    if (c.actif !== null) {
      params = params.set('actif', c.actif);
    }
    if (c.recherche.trim()) {
      params = params.set('recherche', c.recherche.trim());
    }
    return this.http.get<PageComptes>(this.base, { params });
  }

  creer(d: DemandeCompte): Observable<Compte> {
    return this.http.post<Compte>(this.base, d);
  }

  modifier(id: number, d: DemandeCompte): Observable<Compte> {
    return this.http.put<Compte>(`${this.base}/${id}`, d);
  }

  activer(id: number, actif: boolean): Observable<Compte> {
    return this.http.patch<Compte>(`${this.base}/${id}/activation`, { actif });
  }

  /** Envoie un nouveau lien d'activation (l'ancien cesse de fonctionner). */
  renvoyerInvitation(id: number): Observable<void> {
    return this.http.post<void>(`${this.base}/${id}/invitation`, null);
  }
}
