import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Jour de la semaine tel que le serveur l'envoie (java.time.DayOfWeek). */
export type Jour =
  'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

export const JOURS: { valeur: Jour; libelle: string }[] = [
  { valeur: 'MONDAY', libelle: 'Lundi' },
  { valeur: 'TUESDAY', libelle: 'Mardi' },
  { valeur: 'WEDNESDAY', libelle: 'Mercredi' },
  { valeur: 'THURSDAY', libelle: 'Jeudi' },
  { valeur: 'FRIDAY', libelle: 'Vendredi' },
  { valeur: 'SATURDAY', libelle: 'Samedi' },
  { valeur: 'SUNDAY', libelle: 'Dimanche' },
];

/** Réglages d'une période ; heures au format « HH:mm » ou « HH:mm:ss », dates « AAAA-MM-JJ ». */
export interface ReglagesPeriode {
  dateDebut: string;
  dateFin: string;
  heureDebut: string;
  heureFin: string;
  dureeMinutes: number;
  jours: Jour[];
  pauseDebut: string | null;
  pauseFin: string | null;
}

export interface DemandePeriode extends ReglagesPeriode {
  /** Confirmation explicite quand la filière a déjà des créneaux. */
  remplacer: boolean;
}

export interface Periode extends ReglagesPeriode {
  decideur: string;
  dateDecision: string;
}

export interface Creneau {
  id: number;
  date: string;
  heureDebut: string;
  heureFin: string;
}

export interface PeriodeFiliere {
  filiereId: number;
  code: string;
  nom: string;
  periode: Periode | null;
  creneaux: Creneau[];
  /** Soutenances du planning brouillon qui utilise ces créneaux (US-41), null sans planning. */
  soutenancesPlanifiees: number | null;
}

/** Valeurs proposées par défaut et garde-fous, fournis par le serveur. */
export interface ValeursParDefaut {
  heureDebut: string;
  heureFin: string;
  dureeMinutes: number;
  jours: Jour[];
  dureeMinMinutes: number;
  dureeMaxMinutes: number;
  joursMax: number;
}

export interface Periodes {
  annee: string;
  debutAnnee: string;
  finAnnee: string;
  defauts: ValeursParDefaut;
  filieres: PeriodeFiliere[];
}

/** Appels de l'API des périodes et créneaux de soutenance (US-39). */
@Injectable({ providedIn: 'root' })
export class PeriodesApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/soutenances/periodes';

  lister(): Observable<Periodes> {
    return this.http.get<Periodes>(this.base);
  }

  definir(filiereId: number, d: DemandePeriode): Observable<PeriodeFiliere> {
    return this.http.put<PeriodeFiliere>(`${this.base}/${filiereId}`, d);
  }
}
