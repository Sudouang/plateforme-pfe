import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Où en est le livrable d'un jalon, d'après sa dernière version. */
export type Etat = 'AUCUN' | 'EN_ATTENTE' | 'A_REVOIR' | 'VALIDE';

export interface ProjetResume {
  id: number;
  titre: string;
  encadrant: string;
  entreprise: string | null;
  etudiants: string;
}

export interface Etapes {
  binomesAutorises: boolean;
  binomeComplet: boolean;
  camarade: string | null;
  invitationEnvoyee: string | null;
  invitationsRecues: number;
  voeux: number;
  dateLimiteVoeux: string | null;
  voeuxOuverts: boolean;
}

export interface Echeance {
  jalonId: number;
  nom: string;
  dateLimite: string;
  /** Jours restants ; négatifs une fois la date limite passée. */
  jours: number;
  etat: Etat;
  version: number | null;
}

export interface Relecture {
  jalon: string;
  version: number;
  statut: Exclude<Etat, 'AUCUN' | 'EN_ATTENTE'>;
  commentaire: string | null;
  reluPar: string;
  reluLe: string;
}

export interface TacheAFaire {
  id: number;
  libelle: string;
  echeance: string | null;
  enRetard: boolean;
}

export interface DerniereReunion {
  id: number;
  date: string;
  resume: string;
  encadrant: string;
  taches: number;
  aFaire: TacheAFaire[];
}

export interface TableauEtudiant {
  annee: string;
  filiere: string;
  projet: ProjetResume | null;
  etapes: Etapes | null;
  prochaine: Echeance | null;
  retards: Echeance[];
  relectures: Relecture[];
  reunion: DerniereReunion | null;
  /** Le résultat de la soutenance est publié (US-53) ; la note n'est jamais dans cette réponse. */
  resultatPublie: boolean;
  /** Année où l'étudiant a soutenu, s'il n'est pas réinscrit cette année (US-80) ; sinon null. */
  dejaSoutenu?: string | null;
}

@Injectable({ providedIn: 'root' })
export class TableauEtudiantApi {
  private readonly http = inject(HttpClient);

  tableau(): Observable<TableauEtudiant> {
    return this.http.get<TableauEtudiant>('/api/tableau-de-bord/etudiant');
  }
}
