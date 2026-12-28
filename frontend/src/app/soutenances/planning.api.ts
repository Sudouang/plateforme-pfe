import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, map, Observable } from 'rxjs';
import { erreurLisible, FichierTelecharge, nomDuFichier } from '../sujets/sujets.api';

export type Algorithme = 'GLOUTON' | 'TIMEFOLD';

export const ALGORITHMES: Record<Algorithme, string> = {
  GLOUTON: 'glouton',
  TIMEFOLD: 'Timefold',
};
export type RoleJury = 'PRESIDENT' | 'RAPPORTEUR' | 'ENCADRANT' | 'EXAMINATEUR';

export const ROLES_JURY: Record<RoleJury, string> = {
  PRESIDENT: 'Président',
  RAPPORTEUR: 'Rapporteur',
  ENCADRANT: 'Encadrant',
  EXAMINATEUR: 'Examinateur',
};

export interface ProjetVue {
  sujet: string;
  etudiants: string[];
  encadrant: string;
  encadrantExterne: boolean;
}

export interface MembreVue {
  role: RoleJury;
  nom: string;
  /**
   * Juré qui n'est plus dans la liste des jurés autorisés actifs (retiré, compte désactivé) ;
   * toujours faux pour l'encadrant, qui siège d'office (US-76).
   */
  horsListe: boolean;
}

export interface SoutenanceVue {
  id: number;
  date: string;
  heureDebut: string;
  heureFin: string;
  salle: string;
  statut: 'BROUILLON' | 'PLANIFIEE';
  projet: ProjetVue;
  jury: MembreVue[];
  /** Créneau et salle, pour la grille de déplacement (US-44). */
  creneauId: number;
  salleId: number;
  /** Déplacée à la main depuis la génération (US-44). */
  deplacee: boolean;
  /** Un membre du jury a été remplacé, ou deux ont échangé leurs rôles, à la main (US-76). */
  juryModifie: boolean;
  /** Non placée par la génération, placée à la main depuis (US-77). */
  placeeALaMain: boolean;
}

/** Une ligne de la grille : un créneau de la période (US-44). */
export interface CreneauVue {
  id: number;
  date: string;
  heureDebut: string;
  heureFin: string;
}

/** Une colonne de la grille : une salle active, ou encore utilisée par le planning (US-44). */
export interface SalleVue {
  id: number;
  nom: string;
}

/** Le dernier ajustement manuel : déplacement (US-44) ou changement de jury (US-76). */
export interface AjustementVue {
  auteur: string;
  date: string;
}

/** État d'une case pour la soutenance à déplacer, calculé par le serveur (US-44). */
export interface PlaceSalle {
  salleId: number;
  nom: string;
  possible: boolean;
  /** La place actuelle : la reposer ne fait rien. */
  actuelle: boolean;
  /** Pourquoi la case est refusée ; null si elle est possible. */
  raison: string | null;
}

export interface PlaceCreneau {
  creneauId: number;
  date: string;
  heureDebut: string;
  heureFin: string;
  salles: PlaceSalle[];
}

export interface Places {
  version: number;
  soutenanceId: number;
  creneaux: PlaceCreneau[];
}

/** Rôles qui se remplacent : l'encadrant interne siège d'office (US-76, H-24). */
export type RoleRemplacable = Exclude<RoleJury, 'ENCADRANT'>;

/** Une personne proposée pour un rôle du jury, calculée par le serveur (US-76). */
export interface ChoixJure {
  utilisateurId: number;
  nom: string;
  /** Jurys où la personne siège dans ce planning (cette filière), tous rôles confondus. */
  jurys: number;
  /** Le membre qui tient le rôle : le reprendre ne fait rien. */
  actuel: boolean;
  possible: boolean;
  /** Membre de ce jury : il échangera son rôle (celui-ci) avec le membre actuel. */
  echange: RoleJury | null;
  /**
   * Pourquoi la personne est refusée ; pour un échange possible, le problème qu'il ne corrige pas.
   * null si rien.
   */
  raison: string | null;
}

export interface ChoixJury {
  version: number;
  soutenanceId: number;
  role: RoleRemplacable;
  /** Nom du membre actuel. */
  actuel: string;
  /** Le membre actuel, les échanges, les possibles (les moins chargés d'abord), puis les refusés. */
  jures: ChoixJure[];
}

/** Fin des messages du serveur qui demandent de relire le planning (version dépassée, planning disparu). */
export const A_RECHARGER = 'la page va se recharger.';

/** Cause principale d'une soutenance non placée (US-43) ; les quatre premières sont démontrées. */
export type CauseNonPlacement =
  | 'ENCADRANT_INDISPONIBLE'
  | 'ENCADRANT_PRIS_AILLEURS'
  | 'SALLES_PRISES_AILLEURS'
  | 'JURES_INSUFFISANTS'
  | 'CONCURRENCE'
  | 'PLACE_ENCORE_LIBRE';

/** Ce qui arrête une soutenance non placée sur un créneau de la période (US-43). */
export type Blocage =
  | 'ENCADRANT_INDISPONIBLE'
  | 'ENCADRANT_PRIS_AILLEURS'
  | 'SALLES_PRISES_AILLEURS'
  | 'JURES_INSUFFISANTS'
  | 'ENCADRANT_PRIS_BROUILLON'
  | 'SALLES_PRISES_BROUILLON'
  | 'JURES_PRIS_BROUILLON'
  | 'LIBRE';

export interface CreneauxBloques {
  blocage: Blocage;
  creneaux: number;
}

export interface NonPlaceeVue {
  projet: ProjetVue;
  /** Le constat en toutes lettres : ce qui bloque, qui est concerné, et la répartition des créneaux. */
  motif: string;
  /** null pour un planning généré avant l'US-43 : seul le motif s'affiche. */
  cause: CauseNonPlacement | null;
  /** Blocage le plus fréquent, hors créneaux libres : il guide « que faire ». */
  blocagePrincipal: Blocage | null;
  /** Créneaux de la période par blocage, du plus fréquent au moins fréquent. */
  repartition: CreneauxBloques[];
  /** L'utilisateur connecté encadre ce projet : il peut saisir lui-même ses disponibilités. */
  vousEtesEncadrant: boolean;
  /** Le projet, pour placer sa soutenance à la main (US-77). */
  projetId: number;
  /** Projet abandonné depuis la génération : sa soutenance ne se place pas (H-25). */
  abandonne: boolean;
}

/**
 * Contraintes souples C-07 à C-10 (US-42), avant pondération, et leur total pondéré : plus il est
 * bas, mieux c'est. Absente pour un planning généré avant l'US-42.
 */
export interface Qualite {
  equilibre: number;
  trous: number;
  specialite: number;
  salles: number;
  total: number;
}

export interface PlanningVue {
  algorithme: Algorithme;
  decideur: string;
  dateGeneration: string;
  /** Durée de toute la génération : lecture, calcul et enregistrement. */
  dureeMs: number;
  qualite: Qualite | null;
  /** La liste des jurés autorisés a changé depuis la génération (US-75). */
  aRegenerer: boolean;
  soutenances: SoutenanceVue[];
  nonPlacees: NonPlaceeVue[];
  /** Identifiant et version, à renvoyer avec un déplacement (US-44). */
  id: number;
  version: number;
  /**
   * Ajustements faits à la main depuis la génération, et le plus récent (US-44, US-76, US-77) ;
   * parmi eux, les déplacements et les placements, le reste étant des changements de jury.
   */
  ajustements: number;
  deplacements: number;
  placements: number;
  dernierAjustement: AjustementVue | null;
  /** Créneaux de la période et salles : lignes et colonnes de la grille (US-44). */
  creneaux: CreneauVue[];
  salles: SalleVue[];
  /** Membres du jury hors de la liste des jurés autorisés actifs, encadrants exclus (US-76). */
  horsListe: number;
  /** Auteur et date de la publication ; null pour un brouillon (US-45). */
  publication: PublicationVue | null;
  /** Publications retirées de la filière cette année, même avant une nouvelle génération (US-79). */
  retraits: number;
}

/** Qui a publié le planning, et quand (US-45). */
export interface PublicationVue {
  auteur: string;
  date: string;
}

/**
 * Ce qui empêche de publier (US-45) : la soutenance, la raison avec les données du moment, et ce que
 * l'utilisateur peut faire. soutenanceId, date, heureDebut et salle sont null pour un projet qui
 * n'est pas dans le planning ; projet est null pour une contrainte qui ne vise aucun projet.
 */
export interface BlocagePublication {
  soutenanceId: number | null;
  projet: string | null;
  date: string | null;
  heureDebut: string | null;
  salle: string | null;
  raison: string;
  remede: string;
}

/** Une soutenance non placée, que la publication laissera non planifiée (US-45). */
export interface NonPlaceeAPublier {
  projetId: number;
  sujet: string;
  abandonne: boolean;
}

/** La vérification avant publication, avec les données du moment (US-45, H-26). */
export interface ControlesPublication {
  version: number;
  /** Soutenances placées, qui seront planifiées. */
  soutenances: number;
  /** Vide si la publication est possible. */
  blocages: BlocagePublication[];
  /** À lire, sans empêcher la publication. */
  avertissements: string[];
  nonPlacees: NonPlaceeAPublier[];
}

export interface PlanningFiliere {
  filiereId: number;
  code: string;
  nom: string;
  /** Créneaux de la période de la filière (0 si elle n'est pas définie). */
  creneaux: number;
  /** Projets à soutenir, sans les projets abandonnés. */
  projets: number;
  /**
   * Jurés de la liste enregistrée, actifs ou non ; null tant qu'elle n'est pas enregistrée : la
   * génération est alors refusée (US-75).
   */
  juresAutorises: number | null;
  planning: PlanningVue | null;
}

export interface Plannings {
  annee: string;
  sallesActives: number;
  filieres: PlanningFiliere[];
  /** Un calcul est en cours, pour une filière quelconque de l'INSTA (un seul à la fois). */
  calculEnCours: boolean;
  /** Code de la filière en cours de calcul, si elle fait partie du périmètre de l'appelant. */
  filiereEnCalcul: string | null;
}

/** Les places d'une soutenance non placée, pour la version donnée du planning (US-77). */
export interface PlacesProjet {
  version: number;
  projetId: number;
  creneaux: PlaceCreneau[];
}

/** Un membre du jury proposé ; l'encadrant interne siège d'office et ne se change pas (US-77). */
export interface MembrePropose {
  role: RoleJury;
  utilisateurId: number;
  nom: string;
  dOffice: boolean;
}

/**
 * Le jury proposé pour une place, selon la règle du glouton, et les jurés autorisés actifs qui
 * peuvent le modifier : possibles d'abord, puis refusés avec leur raison (US-77, H-25).
 */
export interface PropositionJury {
  version: number;
  projetId: number;
  creneauId: number;
  salleId: number;
  membres: MembrePropose[];
  jures: ChoixJure[];
}

/** Ce que renvoie le dialogue de placement : la place et une personne par place libre du jury. */
export interface DemandePlacement {
  creneauId: number;
  salleId: number;
  jury: Partial<Record<RoleRemplacable, number>>;
}

/**
 * Planning des soutenances par filière (US-41, US-42), son ajustement à la main : déplacement
 * (US-44), changement de jury (US-76) et placement d'une soutenance non placée (US-77), puis sa
 * publication (US-45).
 */
/** Qui serait convoqué maintenant, en nombre de personnes (US-78). */
export interface ApercuConvocations {
  jures: number;
  etudiants: number;
  externes: number;
  avis: number;
  /** Personnes au compte désactivé, qui ne recevront rien. */
  nonConvoques: string[];
}

/** L'envoi de la publication en cours (US-78). « Acceptées » ne veut pas dire « reçues ». */
export interface EnvoiConvocations {
  auteur: string;
  date: string;
  enCours: boolean;
  /** Des messages restent à envoyer alors que plus rien ne tourne (redémarrage du serveur). */
  interrompu: boolean;
  acceptees: number;
  echecs: number;
  aEnvoyer: number;
  nonConvoques: number;
  nomsNonConvoques: string[];
}

export interface EtatConvocations {
  planningId: number;
  version: number;
  apercu: ApercuConvocations;
  envoi: EnvoiConvocations | null;
}

/** Ce que ferait le retrait de la publication maintenant (US-79, H-28). */
export interface ApercuRetrait {
  version: number;
  /** Raison pour laquelle le retrait est impossible, ou null. */
  refus: string | null;
  /** Personnes qui recevront un avis : leur convocation n'est plus valable. */
  aPrevenir: number;
  /** Comptes désactivés depuis la convocation : ils ne recevront rien. */
  nonPrevenus: string[];
  convocationsEnvoyees: boolean;
  /** Début de la première soutenance : le retrait est refusé dès cet instant. */
  premiereSoutenance: string | null;
}

/** L'avis envoyé après un retrait, et l'état de ses messages (US-79). */
export interface AvisRetrait {
  enCours: boolean;
  interrompu: boolean;
  acceptees: number;
  echecs: number;
  aEnvoyer: number;
  nonPrevenus: number;
  nomsNonPrevenus: string[];
  reprisePossible: boolean;
  /** Pourquoi la reprise n'est plus proposée (nouvelle publication), ou null. */
  sansReprise: string | null;
}

/** Un retrait de publication : l'ancienne publication, le retrait et son motif interne. */
export interface RetraitVue {
  id: number;
  publiePar: string;
  publieLe: string;
  retirePar: string;
  retireLe: string;
  motif: string;
  /** null si personne n'avait été notifié d'une convocation. */
  avis: AvisRetrait | null;
}

export interface Retraits {
  filiereId: number;
  retraits: RetraitVue[];
}

@Injectable({ providedIn: 'root' })
export class PlanningApi {
  private readonly http = inject(HttpClient);

  lister(): Observable<Plannings> {
    return this.http.get<Plannings>('/api/plannings');
  }

  /** US-46 : le planning publié en PDF, à afficher, avec le nom donné par le serveur. */
  pdf(planningId: number, code: string): Observable<FichierTelecharge> {
    return this.http
      .get(`/api/plannings/${planningId}/pdf`, { responseType: 'blob', observe: 'response' })
      .pipe(
        map((r) => ({
          nom: nomDuFichier(r, `planning-${code}.pdf`),
          contenu: r.body ?? new Blob(),
        })),
        catchError((e: unknown) => erreurLisible(e)),
      );
  }

  /** remplacer : confirmation explicite quand la filière a déjà un planning brouillon. */
  generer(
    filiereId: number,
    algorithme: Algorithme,
    remplacer: boolean,
  ): Observable<PlanningFiliere> {
    return this.http.post<PlanningFiliere>('/api/plannings/generer', {
      filiereId,
      algorithme,
      remplacer,
    });
  }

  /** État de chaque case de la grille pour déplacer cette soutenance (US-44). */
  places(planningId: number, soutenanceId: number): Observable<Places> {
    return this.http.get<Places>(`/api/plannings/${planningId}/soutenances/${soutenanceId}/places`);
  }

  /** Déplace la soutenance, jury conservé ; le serveur refuse ce qui viole une contrainte dure. */
  deplacer(
    planningId: number,
    soutenanceId: number,
    creneauId: number,
    salleId: number,
    version: number,
  ): Observable<PlanningFiliere> {
    return this.http.put<PlanningFiliere>(
      `/api/plannings/${planningId}/soutenances/${soutenanceId}/place`,
      { creneauId, salleId, version },
    );
  }

  /** Personnes proposées pour ce rôle du jury, avec la raison des refus (US-76). */
  choixJury(
    planningId: number,
    soutenanceId: number,
    role: RoleRemplacable,
  ): Observable<ChoixJury> {
    return this.http.get<ChoixJury>(
      `/api/plannings/${planningId}/soutenances/${soutenanceId}/jury/${role}/choix`,
    );
  }

  /**
   * Met cette personne au rôle donné ; si elle siège déjà dans ce jury, les deux membres échangent
   * leurs rôles. Le serveur refuse ce qui viole une contrainte dure.
   */
  changerMembre(
    planningId: number,
    soutenanceId: number,
    role: RoleRemplacable,
    utilisateurId: number,
    version: number,
  ): Observable<PlanningFiliere> {
    return this.http.put<PlanningFiliere>(
      `/api/plannings/${planningId}/soutenances/${soutenanceId}/jury/${role}`,
      { utilisateurId, version },
    );
  }

  /** Places de la période pour cette soutenance non placée, avec la raison des refus (US-77). */
  placesNonPlacee(planningId: number, projetId: number): Observable<PlacesProjet> {
    return this.http.get<PlacesProjet>(
      `/api/plannings/${planningId}/non-placees/${projetId}/places`,
    );
  }

  /** Jury proposé pour cette place, selon la règle du glouton, et les jurés possibles (US-77). */
  propositionJury(
    planningId: number,
    projetId: number,
    creneauId: number,
    salleId: number,
  ): Observable<PropositionJury> {
    return this.http.get<PropositionJury>(
      `/api/plannings/${planningId}/non-placees/${projetId}/jury`,
      { params: { creneauId, salleId } },
    );
  }

  /** Ce qui empêcherait de publier maintenant, les avertissements et les non placées (US-45). */
  controlesPublication(planningId: number): Observable<ControlesPublication> {
    return this.http.get<ControlesPublication>(`/api/plannings/${planningId}/publication`);
  }

  /**
   * Publie le planning (US-45). Le serveur refait tous les contrôles et exige que les soutenances
   * non placées confirmées soient exactement celles du planning.
   */
  publier(
    planningId: number,
    version: number,
    nonPlaceesConfirmees: number[],
  ): Observable<PlanningFiliere> {
    return this.http.post<PlanningFiliere>(`/api/plannings/${planningId}/publication`, {
      version,
      nonPlaceesConfirmees,
    });
  }

  /** Place la soutenance avec ce jury ; le serveur refuse ce qui viole une contrainte dure. */
  placer(
    planningId: number,
    projetId: number,
    demande: DemandePlacement,
    version: number,
  ): Observable<PlanningFiliere> {
    return this.http.post<PlanningFiliere>(
      `/api/plannings/${planningId}/non-placees/${projetId}/placement`,
      { ...demande, version },
    );
  }

  /** Aperçu des destinataires et état de l'envoi des convocations (US-78). */
  convocations(planningId: number): Observable<EtatConvocations> {
    return this.http.get<EtatConvocations>(`/api/plannings/${planningId}/convocations`);
  }

  /** Envoie les convocations d'un planning publié ; les e-mails partent ensuite en arrière-plan. */
  envoyerConvocations(planningId: number, version: number): Observable<EtatConvocations> {
    return this.http.post<EtatConvocations>(`/api/plannings/${planningId}/convocations`, {
      version,
    });
  }

  /** Renvoie les échecs et les messages restés à envoyer, convoque les comptes réactivés. */
  reprendreConvocations(planningId: number): Observable<EtatConvocations> {
    return this.http.post<EtatConvocations>(
      `/api/plannings/${planningId}/convocations/reprise`,
      {},
    );
  }

  /** Ce que ferait le retrait de la publication : refus éventuel et personnes à prévenir (US-79). */
  apercuRetrait(planningId: number): Observable<ApercuRetrait> {
    return this.http.get<ApercuRetrait>(`/api/plannings/${planningId}/retrait`);
  }

  /** Retire la publication : le planning revient au brouillon et l'avis part automatiquement. */
  retirerPublication(
    planningId: number,
    version: number,
    motif: string,
  ): Observable<PlanningFiliere> {
    return this.http.post<PlanningFiliere>(`/api/plannings/${planningId}/retrait`, {
      version,
      motif,
    });
  }

  /** Les retraits de publication de la filière pour l'année active (US-79). */
  retraits(filiereId: number): Observable<Retraits> {
    return this.http.get<Retraits>('/api/plannings/retraits', { params: { filiereId } });
  }

  /** Renvoie les avis de retrait en échec ou restés à envoyer. */
  reprendreAvis(retraitId: number): Observable<Retraits> {
    return this.http.post<Retraits>(`/api/plannings/retraits/${retraitId}/reprise`, {});
  }
}
