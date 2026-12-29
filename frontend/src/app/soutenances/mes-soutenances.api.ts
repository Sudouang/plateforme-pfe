import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Un membre du jury : son rôle en minuscules (« président ») et son nom. */
export interface MembreVue {
  role: string;
  nom: string;
}

/**
 * Une soutenance de la personne connectée (US-48, H-29), telle que la décrit sa convocation.
 * `date` et les heures sont déjà à l'heure du Tchad : elles s'affichent telles quelles.
 */
export interface MaSoutenance {
  /** Relie la soutenance à son résultat (US-53) ; `null` pour un projet non placé. */
  soutenanceId: number | null;
  filiereCode: string;
  filiereNom: string;
  /** `false` : projet non placé dans un planning publié ; date, heures, salle et jury sont vides. */
  planifiee: boolean;
  date: string | null;
  heureDebut: string | null;
  heureFin: string | null;
  salle: string | null;
  projet: string;
  etudiants: string[];
  jury: MembreVue[];
  /** Rôle en minuscules (« rapporteur », « invité(e), encadrant du projet ») ; `null` pour un étudiant. */
  role: string | null;
  /** La soutenance que cette personne note, comme membre du jury ; `null` pour les autres. */
  aNoter: number | null;
  /** L'heure de début est atteinte, d'après le serveur : la saisie des notes est ouverte. */
  commencee: boolean;
  /** L'heure de fin est atteinte, d'après le serveur (heure de N'Djamena). */
  passee: boolean;
}

/** US-54 : les soutenances de l'étudiant pendant une année qui n'est plus active. */
export interface AnneePrecedente {
  annee: string;
  soutenances: MaSoutenance[];
}

@Injectable({ providedIn: 'root' })
export class MesSoutenancesApi {
  private readonly http = inject(HttpClient);

  /** L'identité vient du jeton : aucun paramètre. */
  mes(): Observable<MaSoutenance[]> {
    return this.http.get<MaSoutenance[]>('/api/soutenances/mes-soutenances');
  }

  /** Réservé à l'étudiant ; la plus récente d'abord. */
  anneesPrecedentes(): Observable<AnneePrecedente[]> {
    return this.http.get<AnneePrecedente[]>('/api/soutenances/mes-soutenances/annees-precedentes');
  }
}
