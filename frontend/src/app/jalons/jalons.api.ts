import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, Observable } from 'rxjs';
import { erreurLisible } from '../sujets/sujets.api';
import { EtatEtiquette } from '../commun/etiquette';

/** Une filière compte au plus 12 jalons (US-26). */
export const MAX_JALONS = 12;

/** Un livrable pèse 20 Mo au plus (US-27, BNF-02). */
export const TAILLE_MAX_LIVRABLE = 20 * 1024 * 1024;

export interface JalonVue {
  id: number;
  nom: string;
  dateLimite: string;
  /** Vrai quand la date limite est dépassée. */
  passe: boolean;
}

export interface JalonsFiliere {
  filiereId: number;
  code: string;
  nom: string;
  jalons: JalonVue[];
  projets: number;
  modifiePar: string | null;
  modifieLe: string | null;
}

export interface Jalons {
  annee: string;
  debutAnnee: string;
  finAnnee: string;
  proposes: string[];
  filieres: JalonsFiliere[];
}

export interface LigneJalon {
  id: number | null;
  nom: string;
  dateLimite: string;
}

/** Le commentaire de relecture compte 2 000 caractères au plus (US-29). */
export const COMMENTAIRE_MAX = 2000;

/** Relecture d'une version par l'encadrant (US-29). */
export type StatutRelecture = 'EN_ATTENTE' | 'A_REVOIR' | 'VALIDE';

/** État de l'étiquette (US-64) qui affiche le statut de relecture d'une version. */
export const ETATS_RELECTURE: Record<StatutRelecture, EtatEtiquette> = {
  EN_ATTENTE: 'info',
  A_REVOIR: 'attention',
  VALIDE: 'succes',
};

/** Une version déposée pour un jalon (US-27), et sa relecture (US-29). */
export interface LivrableVue {
  id: number;
  jalonId: number;
  version: number;
  nomFichier: string;
  format: 'PDF' | 'ZIP';
  taille: number;
  deposePar: string;
  deposeLe: string;
  /** Déposée après la date limite du jalon. */
  enRetard: boolean;
  statut: StatutRelecture;
  /** Commentaire, auteur et date de la relecture ; nuls tant que la version attend. */
  commentaire: string | null;
  reluPar: string | null;
  reluLe: string | null;
}

export interface ProjetSuivi {
  id: number;
  titre: string;
  etudiants: string;
  /** Toutes les versions, les plus récentes d'abord pour chaque jalon. */
  livrables: LivrableVue[];
  /** Jour de la reprise d'un projet non soutenu (US-80) ; un jalon passé avant n'est pas en retard. */
  reprisLe?: string | null;
}

export interface SuiviFiliere {
  code: string;
  nom: string;
  jalons: JalonVue[];
  projets: ProjetSuivi[];
}

export interface MesJalons {
  annee: string;
  filieres: SuiviFiliere[];
}

@Injectable({ providedIn: 'root' })
export class JalonsApi {
  private readonly http = inject(HttpClient);

  jalons(): Observable<Jalons> {
    return this.http.get<Jalons>('/api/jalons');
  }

  definir(filiereId: number, jalons: LigneJalon[]): Observable<JalonsFiliere> {
    return this.http.put<JalonsFiliere>(`/api/jalons/${filiereId}`, { jalons });
  }

  mesJalons(): Observable<MesJalons> {
    return this.http.get<MesJalons>('/api/jalons/mes-jalons');
  }

  /** Envoi brut (pas de formulaire multipart) : le serveur lit le flux et s'arrête à 20 Mo. */
  deposer(jalonId: number, fichier: File): Observable<LivrableVue> {
    return this.http.post<LivrableVue>(`/api/livrables/jalons/${jalonId}`, fichier, {
      headers: {
        'Content-Type': 'application/octet-stream',
        'X-Nom-Fichier': encodeURIComponent(fichier.name),
      },
    });
  }

  /** L'encadrant marque la dernière version « à revoir » ou « validée » (US-29). */
  relire(
    livrableId: number,
    statut: StatutRelecture,
    commentaire: string | null,
  ): Observable<LivrableVue> {
    return this.http.put<LivrableVue>(`/api/livrables/${livrableId}/relecture`, {
      statut,
      commentaire,
    });
  }

  telecharger(livrableId: number): Observable<Blob> {
    return this.http
      .get(`/api/livrables/${livrableId}/fichier`, { responseType: 'blob' })
      .pipe(catchError((e: unknown) => erreurLisible(e)));
  }
}
