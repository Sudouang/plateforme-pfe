import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Étudiants de la filière pourvus d'un projet ; pourcentage arrondi, null sans étudiant. */
export interface TauxAffectation {
  etudiants: number;
  affectes: number;
  pourcentage: number | null;
  projets: number;
}

/** Sujets visant la filière, hors brouillons ; « pourvus » : retenus par un projet. */
export interface EtatSujets {
  soumis: number;
  valides: number;
  refuses: number;
  pourvus: number;
}

/** Offre (sujets validés) et demande (vœux, dont premiers vœux) d'un domaine. */
export interface Domaine {
  nom: string;
  sujets: number;
  voeux: number;
  premiersVoeux: number;
}

/** Projets d'un encadrant dans la filière et toutes filières, face à sa capacité (null : externe). */
export interface Charge {
  encadrantId: number;
  nom: string;
  externe: boolean;
  projetsFiliere: number;
  projets: number;
  capacite: number | null;
  depassement: boolean;
}

export interface StatistiquesFiliere {
  id: number;
  code: string;
  nom: string;
  affectation: TauxAffectation;
  sujets: EtatSujets;
  domaines: Domaine[];
  charges: Charge[];
}

export interface Statistiques {
  annee: string;
  filieres: StatistiquesFiliere[];
}

@Injectable({ providedIn: 'root' })
export class StatistiquesApi {
  private readonly http = inject(HttpClient);

  statistiques(): Observable<Statistiques> {
    return this.http.get<Statistiques>('/api/statistiques');
  }
}
