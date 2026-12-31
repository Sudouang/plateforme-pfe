import { HttpClient, HttpErrorResponse, HttpParams, HttpResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, from, map, Observable, switchMap, throwError } from 'rxjs';
import { ErreurLigne } from '../admin/comptes/comptes.api';
import { EtatEtiquette } from '../commun/etiquette';

export type StatutSujet = 'BROUILLON' | 'SOUMIS' | 'VALIDE' | 'REFUSE' | 'AFFECTE' | 'NON_RETENU';

export interface FiliereCourte {
  id: number;
  code: string;
  nom: string;
}

export interface FiliereOption extends FiliereCourte {
  niveau: 'LICENCE' | 'MASTER' | 'INGENIEUR';
  departementNom: string;
}

export interface DemandeSujet {
  titre: string;
  description: string;
  objectifs: string;
  prerequis: string;
  domaine: string;
  nbEtudiants: number;
  filiereIds: number[];
  technologies: string[];
}

export interface SujetResume {
  id: number;
  titre: string;
  domaine: string;
  nbEtudiants: number;
  statut: StatutSujet;
  annee: string;
  filieres: FiliereCourte[];
  dateModification: string;
  /** Année du projet repris dont ce sujet est la copie (US-80), dans « Mes sujets » ; sinon null. */
  reprisDe?: string | null;
}

export interface Personne {
  id: number;
  nom: string;
  prenom: string;
}

export interface Sujet extends SujetResume {
  description: string;
  objectifs: string;
  prerequis: string | null;
  technologies: string[];
  motifRefus: string | null;
  auteur: Personne;
  /** Entreprise de l'encadrant externe qui propose le sujet (US-19) ; null pour un sujet de l'INSTA. */
  entreprise: string | null;
  dateCreation: string;
  dateSoumission: string | null;
  /** Responsable qui a validé ou refusé le sujet en dernier (US-16). */
  decideur: Personne | null;
  dateDecision: string | null;
  /** Brouillon ou sujet refusé : l'auteur peut encore le modifier ou le retirer (US-15). */
  modifiable: boolean;
  /** Brouillon : l'auteur peut le soumettre au responsable de filière (US-16). */
  soumettable: boolean;
  /** Sujet soumis, et la personne connectée est responsable d'une filière visée (US-16). */
  decidable: boolean;
  /** Pourquoi rien ne se modifie : l'année du sujet n'est pas active ou est archivée (US-54). */
  raisonVerrou: string | null;
  /** Copie du sujet d'un projet repris (US-80), et son premier auteur s'il a changé ; sinon null. */
  reprise?: { annee: string; auteurOrigine: string | null } | null;
}

/** Ligne de la liste « Sujets à valider » (US-16). */
export interface SujetAValider {
  id: number;
  titre: string;
  domaine: string;
  nbEtudiants: number;
  filieres: FiliereCourte[];
  auteur: Personne;
  entreprise: string | null;
  dateSoumission: string;
  /** Le sujet a déjà été refusé une fois, puis corrigé. */
  dejaRefuse: boolean;
}

/** Carte d'un sujet du catalogue (US-17). */
export interface SujetCatalogue {
  id: number;
  titre: string;
  apercu: string;
  domaine: string;
  nbEtudiants: number;
  filieres: FiliereCourte[];
  technologies: string[];
  encadrant: Personne;
  entreprise: string | null;
}

/** Filtres du catalogue ; un champ vide ou null ne filtre pas. */
export interface FiltresCatalogue {
  texte: string;
  filiere: number | null;
  domaine: string;
  technologie: string;
  encadrant: number | null;
}

export interface Catalogue {
  /** Année active, ou null quand aucune n'est ouverte. */
  annee: string | null;
  /** Filière de l'étudiant connecté : seuls ses sujets apparaissent. */
  filiereImposee: FiliereCourte | null;
  totalVisible: number;
  sujets: SujetCatalogue[];
  facettes: {
    filieres: FiliereCourte[];
    domaines: string[];
    technologies: string[];
    encadrants: Personne[];
  };
  /**
   * Binômes permis dans la filière de l'étudiant cette année (US-20) ; sinon, un sujet prévu pour
   * deux y est réalisé seul. Null pour le personnel.
   */
  binomesAutorises: boolean | null;
}

/** Ce qu'est devenu un sujet à comparer (US-57). */
export type SituationProche =
  'REALISE' | 'JAMAIS_REALISE' | 'ATTRIBUE' | 'PROPOSE' | 'EN_ATTENTE' | 'MEME_FICHIER';

export interface SujetProche {
  /** `null` pour une ligne du fichier importé. */
  id: number | null;
  ligne: number | null;
  titre: string;
  annee: string;
  filieres: string[];
  situation: SituationProche;
  /** Les mots en commun qui comptent le plus. */
  mots: string[];
}

/** Les plus proches d'abord ; `total` compte aussi ceux que le serveur n'envoie pas. */
export interface GroupeProches {
  total: number;
  sujets: SujetProche[];
}

/** Les sujets à comparer avec un autre, l'année en cours à part (US-57). */
export interface Comparaison {
  passes: GroupeProches;
  annee: GroupeProches;
  fichier: GroupeProches;
}

/** Sujet lu dans le classeur, prêt à être importé (US-18). */
export interface SujetLu {
  ligne: number;
  titre: string;
  /** Prénom et nom de l'encadrant désigné par son e-mail. */
  encadrant: string;
  domaine: string;
  nbEtudiants: number;
  filieres: string[];
  technologies: string[];
}

/** Rapport d'import Excel (US-18) ; « importe » n'est vrai que si les sujets ont été créés. */
export interface RapportImportSujets {
  lignes: number;
  importe: boolean;
  sujets: SujetLu[];
  erreurs: ErreurLigne[];
  /** Les lignes qui ont des sujets à comparer (US-57) ; `null` si la comparaison n'a pas été faite. */
  comparaison: { ligne: number; comparaison: Comparaison }[] | null;
}

/** Fichiers que le responsable peut télécharger (US-18). */
export type FichierSujets = 'excel' | 'pdf' | 'modele';

const CHEMINS_FICHIERS: Record<FichierSujets, { url: string; nom: string }> = {
  excel: { url: '/api/sujets/export/excel', nom: 'sujets.xlsx' },
  pdf: { url: '/api/sujets/export/pdf', nom: 'catalogue-sujets.pdf' },
  modele: { url: '/api/sujets/import/modele', nom: 'modele-import-sujets.xlsx' },
};

export interface FichierTelecharge {
  nom: string;
  contenu: Blob;
}

/** Nom proposé par le serveur dans « Content-Disposition », sinon celui par défaut. */
export function nomDuFichier(reponse: HttpResponse<Blob>, parDefaut: string): string {
  const entete = reponse.headers.get('Content-Disposition') ?? '';
  const debut = entete.indexOf('filename="');
  if (debut < 0) {
    return parDefaut;
  }
  const nom = entete.slice(
    debut + 'filename="'.length,
    entete.indexOf('"', debut + 'filename="'.length),
  );
  return nom || parDefaut;
}

/** Fait enregistrer le fichier par le navigateur. */
export function enregistrer(f: FichierTelecharge): void {
  const lien = document.createElement('a');
  lien.href = URL.createObjectURL(f.contenu);
  lien.download = f.nom;
  lien.click();
  URL.revokeObjectURL(lien.href);
}

/** En téléchargement, le corps d'une erreur est un Blob : on le relit en JSON pour son « detail ». */
export function erreurLisible(e: unknown): Observable<never> {
  if (!(e instanceof HttpErrorResponse) || !(e.error instanceof Blob)) {
    return throwError(() => e);
  }
  return from(e.error.text()).pipe(
    switchMap((texte) => {
      let corps: unknown = null;
      try {
        corps = JSON.parse(texte);
      } catch {
        corps = null;
      }
      return throwError(
        () =>
          new HttpErrorResponse({
            error: corps,
            status: e.status,
            statusText: e.statusText,
            url: e.url ?? undefined,
          }),
      );
    }),
  );
}

/** Longueur maximale du motif de refus, comme côté serveur. */
export const MAX_MOTIF = 1000;

/** Libellé et style de chaque statut (diagramme d'états du sujet). */
export const STATUTS: Record<StatutSujet, { libelle: string; etat: EtatEtiquette }> = {
  BROUILLON: { libelle: 'Brouillon', etat: 'neutre' },
  SOUMIS: { libelle: 'En attente de validation', etat: 'attention' },
  VALIDE: { libelle: 'Validé', etat: 'succes' },
  REFUSE: { libelle: 'Refusé', etat: 'danger' },
  AFFECTE: { libelle: 'Affecté', etat: 'succes' },
  NON_RETENU: { libelle: 'Non retenu', etat: 'neutre' },
};

/** Appels de l'API des sujets (US-14 à US-18). */
@Injectable({ providedIn: 'root' })
export class SujetsApi {
  private readonly http = inject(HttpClient);

  proposer(d: DemandeSujet): Observable<Sujet> {
    return this.http.post<Sujet>('/api/sujets', d);
  }

  modifier(id: number, d: DemandeSujet): Observable<Sujet> {
    return this.http.put<Sujet>(`/api/sujets/${id}`, d);
  }

  retirer(id: number): Observable<void> {
    return this.http.delete<void>(`/api/sujets/${id}`);
  }

  mesSujets(): Observable<SujetResume[]> {
    return this.http.get<SujetResume[]>('/api/sujets/mes-sujets');
  }

  consulter(id: number): Observable<Sujet> {
    return this.http.get<Sujet>(`/api/sujets/${id}`);
  }

  soumettre(id: number): Observable<Sujet> {
    return this.http.post<Sujet>(`/api/sujets/${id}/soumission`, null);
  }

  aValider(): Observable<SujetAValider[]> {
    return this.http.get<SujetAValider[]>('/api/sujets/a-valider');
  }

  /** Combien de sujets à comparer, pour chaque sujet à valider qui en a (US-57). */
  nombresDeProches(): Observable<{ sujetId: number; nombre: number }[]> {
    return this.http.get<{ sujetId: number; nombre: number }[]>('/api/sujets/a-valider/proches');
  }

  proches(id: number): Observable<Comparaison> {
    return this.http.get<Comparaison>(`/api/sujets/${id}/proches`);
  }

  valider(id: number): Observable<Sujet> {
    return this.http.post<Sujet>(`/api/sujets/${id}/validation`, null);
  }

  refuser(id: number, motif: string): Observable<Sujet> {
    return this.http.post<Sujet>(`/api/sujets/${id}/refus`, { motif });
  }

  catalogue(f: FiltresCatalogue): Observable<Catalogue> {
    let params = new HttpParams();
    for (const [cle, valeur] of Object.entries(f)) {
      const texte = valeur === null ? '' : String(valeur).trim();
      if (texte !== '') {
        params = params.set(cle, texte);
      }
    }
    return this.http.get<Catalogue>('/api/sujets/catalogue', { params });
  }

  /** Export Excel, catalogue PDF ou modèle d'import, avec le nom donné par le serveur. */
  telecharger(quoi: FichierSujets): Observable<FichierTelecharge> {
    const { url, nom } = CHEMINS_FICHIERS[quoi];
    return this.http.get(url, { responseType: 'blob', observe: 'response' }).pipe(
      map((r) => ({ nom: nomDuFichier(r, nom), contenu: r.body ?? new Blob() })),
      catchError((e: unknown) => erreurLisible(e)),
    );
  }

  /** Analyse (simulation) ou importe un classeur Excel de sujets. */
  importer(fichier: File, simulation: boolean): Observable<RapportImportSujets> {
    const donnees = new FormData();
    donnees.append('fichier', fichier);
    return this.http.post<RapportImportSujets>('/api/sujets/import', donnees, {
      params: new HttpParams().set('simulation', simulation),
    });
  }

  domaines(): Observable<string[]> {
    return this.http.get<string[]>('/api/sujets/domaines');
  }

  filieres(): Observable<FiliereOption[]> {
    return this.http.get<FiliereOption[]>('/api/filieres');
  }
}
