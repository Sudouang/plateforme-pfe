import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export type StatutSujet =
  'BROUILLON' | 'SOUMIS' | 'VALIDE' | 'REFUSE' | 'AFFECTE' | 'NON_RETENU' | 'ARCHIVE';

export interface FiliereCourte {
  id: number;
  code: string;
  nom: string;
}

export interface FiliereOption extends FiliereCourte {
  niveau: 'LICENCE' | 'MASTER' | 'INGENIEUR';
  departementNom: string;
}

export interface DemandeSujet {
  titre: string;
  description: string;
  objectifs: string;
  prerequis: string;
  domaine: string;
  nbEtudiants: number;
  filiereIds: number[];
  technologies: string[];
}

export interface SujetResume {
  id: number;
  titre: string;
  domaine: string;
  nbEtudiants: number;
  statut: StatutSujet;
  annee: string;
  filieres: FiliereCourte[];
  dateModification: string;
}

export interface Sujet extends SujetResume {
  description: string;
  objectifs: string;
  prerequis: string | null;
  technologies: string[];
  motifRefus: string | null;
  auteur: { id: number; nom: string; prenom: string };
  dateCreation: string;
}

/** Libellé et style de chaque statut (diagramme d'états du sujet). */
export const STATUTS: Record<StatutSujet, { libelle: string; classe: string }> = {
  BROUILLON: { libelle: 'Brouillon', classe: 'brouillon' },
  SOUMIS: { libelle: 'En attente de validation', classe: 'soumis' },
  VALIDE: { libelle: 'Validé', classe: 'valide' },
  REFUSE: { libelle: 'Refusé', classe: 'refuse' },
  AFFECTE: { libelle: 'Affecté', classe: 'valide' },
  NON_RETENU: { libelle: 'Non retenu', classe: 'brouillon' },
  ARCHIVE: { libelle: 'Archivé', classe: 'brouillon' },
};

/** Appels de l'API des sujets (US-14). */
@Injectable({ providedIn: 'root' })
export class SujetsApi {
  private readonly http = inject(HttpClient);

  proposer(d: DemandeSujet): Observable<Sujet> {
    return this.http.post<Sujet>('/api/sujets', d);
  }

  mesSujets(): Observable<SujetResume[]> {
    return this.http.get<SujetResume[]>('/api/sujets/mes-sujets');
  }

  consulter(id: number): Observable<Sujet> {
    return this.http.get<Sujet>(`/api/sujets/${id}`);
  }

  domaines(): Observable<string[]> {
    return this.http.get<string[]>('/api/sujets/domaines');
  }

  filieres(): Observable<FiliereOption[]> {
    return this.http.get<FiliereOption[]>('/api/filieres');
  }
}
