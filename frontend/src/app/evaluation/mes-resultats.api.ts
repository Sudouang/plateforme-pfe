import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, share } from 'rxjs';

/** La moyenne du jury pour un critère, sur 20, déjà arrondie au centième par le serveur. */
export interface MoyenneCritere {
  libelle: string;
  /** En pourcentage. */
  ponderation: number;
  moyenne: number;
}

/** Un résultat publié de l'étudiant connecté (US-53). */
export interface ResultatEtudiant {
  soutenanceId: number;
  /** Celle enregistrée à la validation, sur 20 : jamais recalculée. */
  noteFinale: number;
  publieLe: string;
  criteres: MoyenneCritere[];
}

@Injectable({ providedIn: 'root' })
export class MesResultatsApi {
  private readonly http = inject(HttpClient);

  /** Partagé entre les cartes affichées ensemble : un seul appel, quel que soit leur nombre. */
  private readonly appel = this.http
    .get<ResultatEtudiant[]>('/api/soutenances/mes-resultats')
    .pipe(share());

  /** Années passées comprises (US-54). Vide avant la publication. L'identité vient du jeton : aucun paramètre. */
  mes(): Observable<ResultatEtudiant[]> {
    return this.appel;
  }
}
