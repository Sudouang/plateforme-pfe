import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Un projet suivi : jalons validés, jalons en retard, réunions et versions à relire. */
export interface ProjetEncadre {
  id: number;
  titre: string;
  filiere: string;
  etudiants: string;
  valides: number;
  jalons: number;
  retards: string[];
  derniereReunion: string | null;
  tachesEnRetard: number;
  aRelire: number;
}

/** Une dernière version en attente de relecture ; « jours » : depuis son dépôt. */
export interface ARelire {
  livrableId: number;
  projetId: number;
  projet: string;
  etudiants: string;
  jalon: string;
  version: number;
  deposeLe: string;
  jours: number;
  enRetard: boolean;
}

export interface TableauEncadrant {
  annee: string;
  projets: ProjetEncadre[];
  aRelire: ARelire[];
}

@Injectable({ providedIn: 'root' })
export class TableauEncadrantApi {
  private readonly http = inject(HttpClient);

  tableau(): Observable<TableauEncadrant> {
    return this.http.get<TableauEncadrant>('/api/tableau-de-bord/encadrant');
  }
}
