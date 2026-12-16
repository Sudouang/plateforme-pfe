import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** État de l'affectation d'une filière (US-23). */
export interface FiliereAffectation {
  filiereId: number;
  code: string;
  nom: string;
  dateLimite: string | null;
  voeuxClos: boolean;
  groupesAvecVoeux: number;
  /** Dernier lancement ; null tant que l'affectation n'a pas été lancée. */
  lanceeLe: string | null;
  affectes: number;
  nonAffectes: number;
}

export interface FilieresAffectation {
  annee: string;
  filieres: FiliereAffectation[];
}

export interface EtudiantAffecte {
  nom: string;
  matricule: string | null;
}

export interface SujetAffecte {
  id: number;
  titre: string;
  encadrant: string;
  entreprise: string | null;
}

/** Sort d'un groupe : ordre de passage, moyenne, sujet obtenu (null si aucun vœu n'était libre). */
export interface LigneAffectation {
  ordre: number;
  groupeId: number;
  membres: EtudiantAffecte[];
  moyenne: number;
  sujet: SujetAffecte | null;
  rangVoeu: number | null;
  nbVoeux: number;
}

export interface Lancement {
  lanceePar: string;
  lanceeLe: string;
  graine: number;
  dureeMs: number;
}

export interface ResultatAffectation {
  annee: string;
  filiereId: number;
  code: string;
  nom: string;
  dateLimite: string | null;
  voeuxClos: boolean;
  groupesAvecVoeux: number;
  /** Étudiants ayant des vœux mais pas de moyenne : ils empêchent le lancement. */
  moyennesManquantes: EtudiantAffecte[];
  lancement: Lancement | null;
  lignes: LigneAffectation[];
  sansVoeux: EtudiantAffecte[];
}

/** Un étudiant de la filière et sa moyenne de l'année (null tant qu'elle n'est pas saisie). */
export interface MoyenneEtudiant {
  etudiantId: number;
  matricule: string;
  nom: string;
  prenom: string;
  moyenne: number | null;
  saisiePar: string | null;
  saisieLe: string | null;
}

export interface Moyennes {
  annee: string;
  filiereId: number;
  code: string;
  nom: string;
  etudiants: MoyenneEtudiant[];
}

export interface MoyenneLue {
  ligne: number;
  matricule: string;
  etudiant: string;
  moyenne: number;
  ancienne: number | null;
}

export interface ErreurLigne {
  ligne: number;
  identite: string;
  messages: string[];
}

/** Rapport d'import ; « importe » n'est vrai que si les moyennes ont été enregistrées. */
export interface RapportMoyennes {
  lignes: number;
  importe: boolean;
  moyennes: MoyenneLue[];
  erreurs: ErreurLigne[];
}

@Injectable({ providedIn: 'root' })
export class AffectationApi {
  private readonly http = inject(HttpClient);

  filieres(): Observable<FilieresAffectation> {
    return this.http.get<FilieresAffectation>('/api/affectations');
  }

  resultat(filiereId: number): Observable<ResultatAffectation> {
    return this.http.get<ResultatAffectation>(`/api/affectations/${filiereId}`);
  }

  /** Lance l'affectation, ou la relance : le résultat précédent est remplacé. */
  lancer(filiereId: number): Observable<ResultatAffectation> {
    return this.http.post<ResultatAffectation>(`/api/affectations/${filiereId}/lancement`, null);
  }

  moyennes(filiereId: number): Observable<Moyennes> {
    return this.http.get<Moyennes>(`/api/moyennes/${filiereId}`);
  }

  /** Enregistre une moyenne ; null l'efface. */
  saisir(
    filiereId: number,
    etudiantId: number,
    moyenne: number | null,
  ): Observable<MoyenneEtudiant> {
    return this.http.put<MoyenneEtudiant>(`/api/moyennes/${filiereId}/${etudiantId}`, { moyenne });
  }

  /** Analyse (simulation) ou importe un CSV de moyennes. */
  importer(filiereId: number, fichier: File, simulation: boolean): Observable<RapportMoyennes> {
    const donnees = new FormData();
    donnees.append('fichier', fichier);
    return this.http.post<RapportMoyennes>(`/api/moyennes/${filiereId}/import`, donnees, {
      params: new HttpParams().set('simulation', simulation),
    });
  }
}
