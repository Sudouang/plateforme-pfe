import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Une filière compte au plus 12 jalons (US-26). */
export const MAX_JALONS = 12;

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

export interface ProjetSuivi {
  id: number;
  titre: string;
  etudiants: string;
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
}
