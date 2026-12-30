import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Un projet non soutenu d'une année passée, avec les étudiants qui peuvent encore le reprendre. */
export interface AReprendre {
  projetId: number;
  filiere: string;
  annee: string;
  titre: string;
  encadrant: string;
  encadrantParti: boolean;
  etudiants: string[];
  /** Pourquoi il ne peut pas être repris pour l'instant ; sinon null. */
  refus: string | null;
}

export interface Repris {
  projetId: number;
  filiere: string;
  titre: string;
  encadrant: string;
  /** Premier auteur du sujet, si l'encadrant a changé ; sinon null. */
  auteurOrigine: string | null;
  etudiants: string[];
  anneeOrigine: string;
  /** Commencé avant la plateforme : il n'y a pas d'ancien projet à consulter. */
  anterieur: boolean;
  reprisLe: string;
  reprisPar: string;
  /** Pourquoi la reprise ne s'annule plus ; sinon null. */
  nonAnnulable: string | null;
}

export interface Reprises {
  annee: string;
  aReprendre: AReprendre[];
  repris: Repris[];
  dejaSoutenus: DejaSoutenu[];
  /** Les filières où l'on peut ajouter un projet d'avant la plateforme. */
  filieres: FiliereReprise[];
}

/** Un étudiant qui a soutenu une année passée : hors des listes de l'année, sauf s'il est réinscrit. */
export interface DejaSoutenu {
  etudiantId: number;
  nom: string;
  matricule: string;
  filiere: string;
  annee: string;
  titre: string;
  /** Il a un groupe cette année : il est réinscrit. */
  dansLesListes: boolean;
  /** Pourquoi la réinscription ne s'annule plus ; sinon null. */
  nonAnnulable: string | null;
  /** Pourquoi il ne peut pas être réinscrit ; sinon null. */
  refus: string | null;
}

export interface FiliereReprise {
  id: number;
  code: string;
  nom: string;
}

/** Ce que le responsable confirme ; le code change si la situation change. */
export interface ConfirmationReprise {
  code: string;
  texte: string;
}

export interface MembreReprise {
  id: number;
  nom: string;
  matricule: string | null;
  refus: string | null;
  confirmation: ConfirmationReprise | null;
}

export interface EncadrantPossible {
  id: number;
  nom: string;
  entreprise: string | null;
  /** null : sans limite. */
  capacite: number | null;
  encadres: number;
  confirmation: ConfirmationReprise | null;
}

/** Tout ce qu'il faut pour décider de reprendre un projet. */
export interface PreparationReprise {
  projetId: number;
  filiere: string;
  annee: string;
  anneeActive: string;
  titre: string;
  encadrant: string;
  encadrantParti: boolean;
  auteurOrigine: string | null;
  refus: string | null;
  /** Déjà en binôme cette année : les deux étudiants reprennent le projet ensemble. */
  ensemble: boolean;
  membres: MembreReprise[];
  confirmations: ConfirmationReprise[];
  encadrants: EncadrantPossible[];
  /** L'effet sur le planning des soutenances de l'année ; null tant qu'il n'y en a pas. */
  planning: string | null;
}

export interface DemandeReprise {
  etudiants: number[];
  encadrantId: number | null;
  confirmations: string[];
}

/** Qui peut continuer un projet commencé avant la plateforme, et qui peut l'encadrer. */
export interface Candidats {
  filiereId: number;
  filiere: string;
  anneeActive: string;
  etudiants: MembreReprise[];
  encadrants: EncadrantPossible[];
  planning: string | null;
}

export interface DemandeAnterieur {
  etudiants: number[];
  titre: string;
  domaine: string;
  description: string;
  encadrantId: number;
  /** « 2023-2024 ». */
  annee: string;
  confirmations: string[];
}

/** « Kaltouma Djibrine – 2 projets sur 5 ». */
export function libelleEncadrant(e: EncadrantPossible): string {
  const charge = `${e.encadres} projet${e.encadres > 1 ? 's' : ''}`;
  return (
    e.nom +
    (e.entreprise ? ` (${e.entreprise})` : '') +
    ` – ${charge}` +
    (e.capacite === null ? '' : ` sur ${e.capacite}`)
  );
}

/** Projets non soutenus repris dans l'année active (US-80). */
@Injectable({ providedIn: 'root' })
export class ReprisesApi {
  private readonly http = inject(HttpClient);

  liste(): Observable<Reprises> {
    return this.http.get<Reprises>('/api/reprises');
  }

  preparer(projetId: number): Observable<PreparationReprise> {
    return this.http.get<PreparationReprise>(`/api/reprises/${projetId}`);
  }

  reprendre(projetId: number, demande: DemandeReprise): Observable<Reprises> {
    return this.http.post<Reprises>(`/api/reprises/${projetId}`, demande);
  }

  candidats(filiereId: number): Observable<Candidats> {
    return this.http.get<Candidats>(`/api/reprises/anterieurs/${filiereId}`);
  }

  ajouter(filiereId: number, demande: DemandeAnterieur): Observable<Reprises> {
    return this.http.post<Reprises>(`/api/reprises/anterieurs/${filiereId}`, demande);
  }

  reinscrire(etudiantId: number): Observable<Reprises> {
    return this.http.post<Reprises>(`/api/reprises/reinscriptions/${etudiantId}`, null);
  }

  annulerReinscription(etudiantId: number): Observable<Reprises> {
    return this.http.delete<Reprises>(`/api/reprises/reinscriptions/${etudiantId}`);
  }

  annuler(projetId: number): Observable<Reprises> {
    return this.http.delete<Reprises>(`/api/reprises/${projetId}`);
  }
}
