import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, map, Observable } from 'rxjs';
import { RoleJury } from '../soutenances/planning.api';
import { erreurLisible, FichierTelecharge, nomDuFichier } from '../sujets/sujets.api';
import { Critere } from './grille-evaluation.api';

export interface ResultatJure {
  role: RoleJury;
  nom: string;
  vous: boolean;
  notesSaisies: number;
  /** Dans l'ordre des critères ; `null` si le serveur ne les envoie pas à cette personne. */
  notes: (number | null)[] | null;
  /** Moyenne exacte, non arrondie. */
  moyenne: number | null;
}

/** La date et les heures sont déjà à l'heure de N'Djamena. */
export interface ResultatSoutenance {
  id: number;
  projet: string;
  etudiants: string[];
  date: string;
  heureDebut: string;
  heureFin: string;
  salle: string;
  commencee: boolean;
  /** La personne connectée est membre de ce jury : elle ne reçoit que ses propres notes. */
  vousSiegez: boolean;
  notesSaisies: number;
  notesAttendues: number;
  /** Sur 20, au centième ; `null` tant qu'une seule note manque. */
  noteFinale: number | null;
  jury: ResultatJure[];
}

export interface ResultatsFiliere {
  filiereId: number;
  code: string;
  nom: string;
  /** Le planning de la filière est publié. */
  publie: boolean;
  /** La filière a une grille d'évaluation. */
  grille: boolean;
  nonPlacees: number;
  criteres: Critere[];
  soutenances: ResultatSoutenance[];
}

export interface Resultats {
  annee: string;
  filieres: ResultatsFiliere[];
}

/** Avancement de la notation et notes finales (US-51), calculés par le serveur à chaque lecture. */
@Injectable({ providedIn: 'root' })
export class ResultatsApi {
  private readonly http = inject(HttpClient);

  resultats(): Observable<Resultats> {
    return this.http.get<Resultats>('/api/filieres/resultats');
  }

  /** Le procès-verbal provisoire en PDF, avec le nom donné par le serveur. */
  procesVerbal(soutenanceId: number): Observable<FichierTelecharge> {
    return this.http
      .get(`/api/soutenances/${soutenanceId}/proces-verbal`, {
        responseType: 'blob',
        observe: 'response',
      })
      .pipe(
        map((r) => ({
          nom: nomDuFichier(r, `proces-verbal-${soutenanceId}.pdf`),
          contenu: r.body ?? new Blob(),
        })),
        catchError((e: unknown) => erreurLisible(e)),
      );
  }
}
