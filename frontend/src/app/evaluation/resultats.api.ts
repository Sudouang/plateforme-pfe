import { HttpClient, HttpParams } from '@angular/common/http';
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
  /** La personne connectée est membre de ce jury : avant la publication, elle ne reçoit que ses notes. */
  vousSiegez: boolean;
  notesSaisies: number;
  notesAttendues: number;
  /** Sur 20, au centième ; `null` tant qu'une seule note manque. */
  noteFinale: number | null;
  jury: ResultatJure[];
  /** À renvoyer pour valider : elle révèle une note changée depuis l'affichage. */
  versionNotes: number;
  /** `null` tant que les notes ne sont pas validées, ou si la validation a été annulée. */
  validation: Validation | null;
  annulations: Annulation[];
  /** Qui peut valider, en une phrase, si la personne connectée siège ; `null` sinon. */
  quiValide: string | null;
}

export interface Validation {
  id: number;
  valideeLe: string;
  valideePar: string;
  /** `null` tant que le résultat n'est pas publié ; ensuite, la validation ne s'annule plus. */
  publieeLe: string | null;
  publieePar: string | null;
}

/** Une validation annulée ; le motif n'est envoyé à une personne qui siège qu'après la publication. */
export interface Annulation {
  noteFinale: number;
  valideeLe: string;
  valideePar: string;
  annuleeLe: string;
  annuleePar: string;
  motif: string | null;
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

export type RaisonNonPublie = 'NON_VALIDEE' | 'NOTE_MANQUANTE' | 'NON_PLACEE';

export interface ProjetNonPublie {
  projet: string;
  etudiants: string[];
  raison: RaisonNonPublie;
  notesSaisies: number;
  notesAttendues: number;
}

/** Ce que ferait la publication maintenant, sans aucune note. */
export interface ApercuPublication {
  /** À renvoyer pour publier : elle change dès qu'une ligne de l'aperçu change. */
  liste: string;
  aPublier: { projet: string; etudiants: string[] }[];
  nonPublies: ProjetNonPublie[];
  dejaPublies: number;
  /** Nombre d'étudiants qui recevront une notification et un e-mail. */
  aPrevenir: number;
  /** Étudiants au compte désactivé : ils ne recevront rien. */
  nonPrevenus: string[];
}

export interface PublicationFaite {
  publies: number;
  prevenus: number;
  nonPrevenus: string[];
}

/** Une année proposée à la lecture ; seuls les résultats de l'année active se modifient (US-54). */
export interface AnneeLue {
  id: number;
  libelle: string;
  etat: 'ACTIVE' | 'NON_ACTIVE' | 'ARCHIVEE';
}

export interface Resultats {
  /** `null` si aucune année n'est choisie ni active. */
  annee: AnneeLue | null;
  annees: AnneeLue[];
  filieres: ResultatsFiliere[];
}

/** Avancement de la notation, notes finales (US-51) validation et publication (US-52), calculés par le serveur. */
@Injectable({ providedIn: 'root' })
export class ResultatsApi {
  private readonly http = inject(HttpClient);

  /** Sans année choisie, le serveur répond pour l'année active. */
  resultats(anneeId: number | null): Observable<Resultats> {
    const params = anneeId === null ? new HttpParams() : new HttpParams().set('anneeId', anneeId);
    return this.http.get<Resultats>('/api/filieres/resultats', { params });
  }

  /** Fige la note finale affichée ; refusé si une note a changé depuis. */
  valider(s: ResultatSoutenance): Observable<ResultatSoutenance> {
    return this.http.post<ResultatSoutenance>(`/api/soutenances/${s.id}/validation`, {
      versionNotes: s.versionNotes,
    });
  }

  annulerValidation(s: ResultatSoutenance, motif: string): Observable<ResultatSoutenance> {
    return this.http.post<ResultatSoutenance>(`/api/soutenances/${s.id}/validation/annulation`, {
      validationId: s.validation?.id,
      motif,
    });
  }

  apercuPublication(filiereId: number): Observable<ApercuPublication> {
    return this.http.get<ApercuPublication>(`/api/filieres/${filiereId}/publication-resultats`);
  }

  /** Publie la liste affichée ; refusé si elle a changé depuis. */
  publier(filiereId: number, liste: string): Observable<PublicationFaite> {
    return this.http.post<PublicationFaite>(`/api/filieres/${filiereId}/publication-resultats`, {
      liste,
    });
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
