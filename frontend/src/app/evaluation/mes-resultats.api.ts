import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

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

  /** Vide avant la publication. L'identité vient du jeton : aucun paramètre. */
  mes(): Observable<ResultatEtudiant[]> {
    return this.http.get<ResultatEtudiant[]>('/api/soutenances/mes-resultats');
  }
}
