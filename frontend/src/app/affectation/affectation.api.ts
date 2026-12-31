import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { FichierTelecharge, nomDuFichier } from '../sujets/sujets.api';

/** État de l'affectation d'une filière (US-23 à US-25). */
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
  /** Publication ; null tant que l'affectation n'est pas publiée. */
  publieeLe: string | null;
  /** Une fois lancée : part (%) des groupes ayant classé des sujets qui ont leur 1er vœu. */
  tauxPremierVoeu: number | null;
  /** Une fois lancée : étudiants de la filière sans sujet, vœux ou non. */
  etudiantsNonAffectes: number | null;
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
  encadrantId: number;
  encadrant: string;
  entreprise: string | null;
}

/** Sujet validé de la filière que personne n'a obtenu ; placesRestantes null : sans limite. */
export interface SujetLibre {
  id: number;
  titre: string;
  nbEtudiants: number;
  encadrantId: number;
  encadrant: string;
  entreprise: string | null;
  placesRestantes: number | null;
}

/**
 * Sort d'un groupe : ordre de passage, moyenne, sujet obtenu (null si aucun). « manuel » : sujet
 * ajusté par le responsable ; « depassement » : son encadrant dépasse sa capacité.
 */
export interface LigneAffectation {
  ordre: number;
  groupeId: number;
  membres: EtudiantAffecte[];
  /** null pour un groupe sans vœux dont un membre n'a pas de moyenne. */
  moyenne: number | null;
  sujet: SujetAffecte | null;
  rangVoeu: number | null;
  nbVoeux: number;
  manuel: boolean;
  depassement: boolean;
  /** Groupe qui n'avait classé aucun sujet, ajouté au résultat par le responsable. */
  sansVoeux: boolean;
}

/** Étudiant seul ou binôme sans vœux, hors du résultat ; on le désigne par l'un de ses membres. */
export interface SansVoeux {
  etudiantId: number;
  membres: EtudiantAffecte[];
}

/** Étudiant dont le projet attend d'être repris : on peut aussi lui attribuer un nouveau sujet. */
export interface AReprendre extends SansVoeux {
  titre: string;
  annee: string;
}

/** Statistiques d'une affectation lancée (US-25). */
export interface Statistiques {
  /** Groupes ayant classé des sujets : la base des rangs et du taux. */
  groupesAvecVoeux: number;
  /** Groupes ayant obtenu leur 1er, 2e… 5e vœu. */
  parRang: number[];
  horsVoeux: number;
  sansSujet: number;
  tauxPremierVoeu: number | null;
  etudiants: number;
  etudiantsAffectes: number;
}

export interface Publication {
  publieePar: string;
  publieeLe: string;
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
  publication: Publication | null;
  lignes: LigneAffectation[];
  sansVoeux: SansVoeux[];
  /** null tant que l'affectation n'est pas lancée. */
  statistiques: Statistiques | null;
  /** Binômes interdits cette année dans la filière : un étudiant seul peut prendre un sujet pour deux. */
  binomesInterdits: boolean;
  sujetsLibres: SujetLibre[];
  /** Étudiants qui reprennent un projet d'une année passée (US-80), hors de l'affectation. */
  etudiantsRepris?: number;
  /** Étudiants dont le projet d'une année passée attend d'être repris (US-80). */
  aReprendre: AReprendre[];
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

  /** Donne au groupe ce sujet, ou lui retire le sien (null) ; forcer : dépasser la capacité. */
  ajuster(
    filiereId: number,
    groupeId: number,
    sujetId: number | null,
    forcer: boolean,
  ): Observable<ResultatAffectation> {
    return this.http.put<ResultatAffectation>(
      `/api/affectations/${filiereId}/groupes/${groupeId}`,
      { sujetId, forcer },
    );
  }

  /**
   * Donne un sujet à un étudiant sans vœux (seul ou en binôme), ou retire le sien (null) ;
   * renoncerReprise : il ne reprendra pas cette année son projet d'une année passée.
   */
  attribuer(
    filiereId: number,
    etudiantId: number,
    sujetId: number | null,
    forcer: boolean,
    renoncerReprise: boolean,
  ): Observable<ResultatAffectation> {
    return this.http.put<ResultatAffectation>(
      `/api/affectations/${filiereId}/etudiants/${etudiantId}`,
      { sujetId, forcer, renoncerReprise },
    );
  }

  /** Résultat au format CSV, une ligne par étudiant. */
  exporter(filiereId: number, code: string): Observable<FichierTelecharge> {
    return this.http
      .get(`/api/affectations/${filiereId}/export`, { responseType: 'blob', observe: 'response' })
      .pipe(
        map((r) => ({
          nom: nomDuFichier(r, `affectation-${code}.csv`),
          contenu: r.body ?? new Blob(),
        })),
      );
  }

  /** Publie l'affectation : projets créés, étudiants et encadrants prévenus. */
  publier(filiereId: number): Observable<ResultatAffectation> {
    return this.http.post<ResultatAffectation>(`/api/affectations/${filiereId}/publication`, null);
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
