import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { RoleJury } from '../soutenances/planning.api';

/** Un critère de la grille et la note de la personne connectée ; `null` tant qu'il n'est pas noté. */
export interface CritereNote {
  id: number;
  libelle: string;
  ponderation: number;
  note: number | null;
  modifieeLe: string | null;
}

/** La soutenance à noter ; la date et les heures sont déjà à l'heure de N'Djamena. */
export interface FicheNotes {
  soutenanceId: number;
  filiereCode: string;
  projet: string;
  etudiants: string[];
  date: string;
  heureDebut: string;
  heureFin: string;
  salle: string;
  role: RoleJury;
  /** L'heure de début est atteinte, d'après le serveur. */
  ouverte: boolean;
  /** Date de la validation des notes (US-52) : elles ne se modifient plus. `null` sinon. */
  valideeLe: string | null;
  /** `null` si la filière n'a pas de grille d'évaluation. */
  versionGrille: number | null;
  criteres: CritereNote[];
}

/** Une note changée ; `valeur` null l'efface, `precedente` est celle affichée avant la saisie. */
export interface NoteChangee {
  critereId: number;
  valeur: number | null;
  precedente: number | null;
}

/** Les notes d'un membre du jury (US-50) : le serveur ne rend jamais celles des autres. */
@Injectable({ providedIn: 'root' })
export class MesNotesApi {
  private readonly http = inject(HttpClient);

  lire(soutenanceId: number): Observable<FicheNotes> {
    return this.http.get<FicheNotes>(`/api/soutenances/${soutenanceId}/mes-notes`);
  }

  enregistrer(
    soutenanceId: number,
    versionGrille: number | null,
    notes: NoteChangee[],
  ): Observable<FicheNotes> {
    return this.http.put<FicheNotes>(`/api/soutenances/${soutenanceId}/mes-notes`, {
      versionGrille,
      notes,
    });
  }
}
