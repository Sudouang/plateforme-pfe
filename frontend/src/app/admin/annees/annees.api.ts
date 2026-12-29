import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { Annee } from '../../core/annee/annee-active.service';

export interface DemandeAnnee {
  libelle: string;
  dateDebut: string;
  dateFin: string;
}

/** Ce qui reste à finir dans une année : des noms, jamais une note (US-54). */
export interface Constat {
  titre: string;
  conseil: string;
  elements: string[];
}

export interface ControleAnnee {
  annee: string;
  /** Pourquoi l'année elle-même ne s'archive pas encore : active ou pas terminée. */
  conditions: string[];
  blocages: Constat[];
  avertissements: Constat[];
  /** À renvoyer telle quelle : le serveur refuse d'archiver si elle a changé. */
  liste: string;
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

  controle(id: number): Observable<ControleAnnee> {
    return this.http.get<ControleAnnee>(`${this.base}/${id}/controle`);
  }

  archiver(id: number, libelle: string, liste: string): Observable<Annee> {
    return this.http.post<Annee>(`${this.base}/${id}/archivage`, { libelle, liste });
  }
}
