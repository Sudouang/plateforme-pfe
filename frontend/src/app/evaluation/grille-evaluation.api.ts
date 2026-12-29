import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface Critere {
  id: number;
  libelle: string;
  /** Part du critère dans la note, en pourcentage entier. */
  ponderation: number;
}

/** Un critère envoyé : sans id, il est nouveau ; sans pondération, le serveur le refuse. */
export interface LigneCritere {
  id: number | null;
  libelle: string;
  ponderation: number | null;
}

export interface GrilleFiliere {
  filiereId: number;
  code: string;
  nom: string;
  /** Null tant que la filière n'a pas de grille : aucune n'est proposée par défaut. */
  version: number | null;
  criteres: Critere[];
  modifieePar: string | null;
  modifieeLe: string | null;
  /** Le jury a commencé à noter : la grille ne se modifie plus (US-50). */
  bloquee: boolean;
}

export interface Grilles {
  annee: string;
  filieres: GrilleFiliere[];
}

/** Grilles d'évaluation des filières (US-49, H-31 : à confirmer par l'INSTA). */
@Injectable({ providedIn: 'root' })
export class GrilleEvaluationApi {
  private readonly http = inject(HttpClient);

  /** Les grilles des filières de l'utilisateur : les siennes, ou toutes pour l'administrateur. */
  grilles(): Observable<Grilles> {
    return this.http.get<Grilles>('/api/filieres/grilles-evaluation');
  }

  lire(filiereId: number): Observable<GrilleFiliere> {
    return this.http.get<GrilleFiliere>(`/api/filieres/${filiereId}/grille-evaluation`);
  }

  /** Remplace la grille ; `version` est celle affichée, pour ne pas écraser le travail d'un autre. */
  enregistrer(
    filiereId: number,
    version: number | null,
    criteres: LigneCritere[],
  ): Observable<GrilleFiliere> {
    return this.http.put<GrilleFiliere>(`/api/filieres/${filiereId}/grille-evaluation`, {
      version,
      criteres,
    });
  }
}
