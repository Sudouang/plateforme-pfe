import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { Role } from '../../core/auth/auth.service';
import { AnneeLue } from '../../evaluation/resultats.api';

const GROUPES: { titre: string; actions: Record<string, string> }[] = [
  {
    titre: 'Sujets',
    actions: {
      SUJET_VALIDE: 'Sujet validé',
      SUJET_REFUSE: 'Sujet refusé',
      SEUIL_SUJETS_MODIFIE: 'Seuil des sujets à comparer changé',
    },
  },
  {
    titre: 'Affectation',
    actions: {
      AFFECTATION_LANCEE: 'Affectation lancée',
      AFFECTATION_RELANCEE: 'Affectation relancée',
      AFFECTATION_ANNULEE: 'Affectation annulée',
      AFFECTATION_AJUSTEE: "Sujet d'un groupe changé",
      AFFECTATION_PUBLIEE: 'Affectation publiée',
    },
  },
  {
    titre: 'Projets repris',
    actions: {
      PROJET_REPRIS: 'Projet repris',
      REPRISE_ANNULEE: 'Reprise annulée',
      PROJET_ANTERIEUR_AJOUTE: "Projet d'avant la plateforme ajouté",
      ETUDIANT_REINSCRIT: 'Étudiant réinscrit',
      REINSCRIPTION_ANNULEE: 'Réinscription annulée',
    },
  },
  {
    titre: 'Notes',
    actions: {
      NOTES_MODIFIEES: "Notes d'un juré enregistrées",
      NOTES_VALIDEES: 'Notes validées',
      VALIDATION_ANNULEE: 'Validation des notes annulée',
      RESULTATS_PUBLIES: 'Résultats publiés',
    },
  },
  {
    titre: 'Moyennes',
    actions: {
      MOYENNE_SAISIE: 'Moyenne saisie',
      MOYENNE_MODIFIEE: 'Moyenne modifiée',
      MOYENNE_EFFACEE: 'Moyenne effacée',
      MOYENNES_IMPORTEES: 'Moyennes importées',
    },
  },
];

/** Les actions gardées par le journal (US-55), rangées comme dans la liste de choix : [code, libellé]. */
export const ACTIONS_JOURNAL = GROUPES.map((g) => ({
  titre: g.titre,
  actions: Object.entries(g.actions),
}));

export const LIBELLES_ACTIONS: Record<string, string> = Object.fromEntries(
  ACTIONS_JOURNAL.flatMap((g) => g.actions),
);

export interface LigneJournal {
  id: number;
  date: string;
  action: string;
  auteur: string;
  /** Celui de l'auteur au moment de l'action. */
  role: Role;
  filieres: string;
  objet: string;
  detail: string | null;
}

export interface PageJournal {
  /** `null` si aucune année n'est choisie ni active. */
  annee: AnneeLue | null;
  annees: AnneeLue[];
  /** Le début du journal : les actions plus anciennes n'y sont pas. */
  ouvertLe: string;
  lignes: LigneJournal[];
  total: number;
  page: number;
  taille: number;
}

export interface CriteresJournal {
  annee: number | null;
  action: string | null;
  /** À partir de 1, comme dans l'adresse. */
  page: number;
}

/** Lecture du journal des actions sensibles (US-55), réservée à l'administrateur. */
@Injectable({ providedIn: 'root' })
export class JournalApi {
  private readonly http = inject(HttpClient);

  lire(c: CriteresJournal): Observable<PageJournal> {
    let params = new HttpParams().set('page', c.page - 1);
    if (c.annee !== null) {
      params = params.set('anneeId', c.annee);
    }
    if (c.action !== null) {
      params = params.set('action', c.action);
    }
    return this.http.get<PageJournal>('/api/admin/journal', { params });
  }
}
