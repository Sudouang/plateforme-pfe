import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { Role } from '../../core/auth/auth.service';
import { Tri } from '../../commun/colonne-triable';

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
  /** Encadrant externe (US-19). */
  entreprise: string | null;
  fonction: string | null;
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
  entreprise: string | null;
  fonction: string | null;
}

export interface PageComptes {
  contenu: Compte[];
  total: number;
  page: number;
  taille: number;
}

/** Colonnes triables de la liste des comptes : la liste fermée du serveur (US-69). */
export type ColonneComptes = 'nom' | 'email' | 'role' | 'statut';

export interface CriteresComptes {
  role: Role | null;
  actif: boolean | null;
  recherche: string;
  page: number;
  taille: number;
  tri: Tri<ColonneComptes>;
}

export interface EtudiantLu {
  ligne: number;
  nom: string;
  prenom: string;
  email: string;
  matricule: string;
  filiereId: number;
  filiereCode: string;
  filiereNom: string;
}

export interface ErreurLigne {
  ligne: number;
  identite: string;
  messages: string[];
}

/** Rapport d'import CSV (US-12) ; « importe » n'est vrai que si les comptes ont été créés. */
export interface RapportImport {
  lignes: number;
  importe: boolean;
  etudiants: EtudiantLu[];
  erreurs: ErreurLigne[];
}

/** Appels de l'API de gestion des comptes (US-11, US-12). */
@Injectable({ providedIn: 'root' })
export class ComptesApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/admin/utilisateurs';

  rechercher(c: CriteresComptes): Observable<PageComptes> {
    let params = new HttpParams()
      .set('page', c.page)
      .set('taille', c.taille)
      .set('tri', c.tri.colonne)
      .set('sens', c.tri.sens);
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

  /** Analyse (simulation) ou importe un fichier CSV d'étudiants. */
  importer(fichier: File, simulation: boolean): Observable<RapportImport> {
    const donnees = new FormData();
    donnees.append('fichier', fichier);
    return this.http.post<RapportImport>(`${this.base}/import`, donnees, {
      params: new HttpParams().set('simulation', simulation),
    });
  }

  /** Envoie un nouveau lien d'activation (l'ancien cesse de fonctionner). */
  renvoyerInvitation(id: number): Observable<void> {
    return this.http.post<void>(`${this.base}/${id}/invitation`, null);
  }
}
