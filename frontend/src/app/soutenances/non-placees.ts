import { Blocage, CauseNonPlacement, NonPlaceeVue } from './planning.api';

/** Étiquette de la cause, en texte : l'état ne repose jamais sur la couleur seule (BNF-07). */
export const CAUSES: Record<CauseNonPlacement, { libelle: string; icone: string }> = {
  ENCADRANT_INDISPONIBLE: { libelle: 'Bloquée : encadrant indisponible', icone: 'block' },
  ENCADRANT_PRIS_AILLEURS: {
    libelle: 'Bloquée : encadrant pris dans une autre filière',
    icone: 'block',
  },
  SALLES_PRISES_AILLEURS: {
    libelle: "Bloquée : salles prises par d'autres filières",
    icone: 'block',
  },
  JURES_INSUFFISANTS: { libelle: 'Bloquée : jurés autorisés insuffisants', icone: 'block' },
  CONCURRENCE: { libelle: 'Non placée dans ce brouillon', icone: 'info' },
  PLACE_ENCORE_LIBRE: { libelle: 'Place encore libre dans ce brouillon', icone: 'event_available' },
};

/** Un conseil : une phrase, et au plus un lien ou un bouton vers l'endroit où agir. */
export interface Conseil {
  texte: string;
  /** Lien vers une page à laquelle l'utilisateur a droit. */
  lien?: { route: string; libelle: string };
  /** Bouton qui ouvre la liste des jurés autorisés de la filière, sur la même page. */
  jures?: boolean;
}

type Action = 'disponibilites' | 'periode' | 'salles' | 'jures';

/** Ce que l'on peut faire contre chaque blocage, du plus utile au moins utile. */
const ACTIONS: Record<Exclude<Blocage, 'LIBRE'>, Action[]> = {
  ENCADRANT_INDISPONIBLE: ['disponibilites', 'periode'],
  ENCADRANT_PRIS_AILLEURS: ['disponibilites', 'periode'],
  SALLES_PRISES_AILLEURS: ['salles', 'periode'],
  JURES_INSUFFISANTS: ['jures'],
  ENCADRANT_PRIS_BROUILLON: ['disponibilites'],
  SALLES_PRISES_BROUILLON: ['salles', 'periode'],
  JURES_PRIS_BROUILLON: ['jures'],
};

/**
 * « Que faire » pour une soutenance non placée (US-43), d'après le blocage le plus fréquent sur les
 * créneaux de la période, pas seulement la dernière étape. Pour une concurrence, l'encadrant pris
 * par d'autres soutenances du brouillon peut aussi ajouter des disponibilités. Un lien n'est proposé
 * que vers une page à laquelle l'utilisateur a droit : la page des salles est réservée à
 * l'administrateur, et chacun ne saisit que ses propres disponibilités (H-14).
 */
export function conseils(n: NonPlaceeVue, code: string, estAdmin: boolean): Conseil[] {
  if (n.cause === null) {
    return [];
  }
  if (n.cause === 'PLACE_ENCORE_LIBRE' || n.blocagePrincipal === null) {
    return [
      {
        texte:
          'Générez à nouveau le brouillon (bouton « Générer à nouveau ») : le calcul pourra ' +
          'utiliser ce créneau.',
      },
    ];
  }
  const actions = [...ACTIONS[n.blocagePrincipal as Exclude<Blocage, 'LIBRE'>]];
  const encadrantPris = n.repartition.some((r) => r.blocage === 'ENCADRANT_PRIS_BROUILLON');
  if (n.cause === 'CONCURRENCE' && encadrantPris && !actions.includes('disponibilites')) {
    actions.push('disponibilites');
  }
  return actions.map((a) => conseil(a, n, code, estAdmin));
}

function conseil(action: Action, n: NonPlaceeVue, code: string, estAdmin: boolean): Conseil {
  switch (action) {
    case 'disponibilites':
      return n.vousEtesEncadrant
        ? {
            texte: 'Déclarez des disponibilités supplémentaires sur la période.',
            lien: { route: '/soutenances/disponibilites', libelle: 'Saisir mes disponibilités' },
          }
        : {
            texte: `Demandez à ${n.projet.encadrant}, l'encadrant, de déclarer des disponibilités supplémentaires sur la période.`,
          };
    case 'periode':
      return {
        texte:
          'Élargissez la période (jours ou heures). Modifier la période supprime ce brouillon : ' +
          'il faudra le générer à nouveau.',
        lien: { route: '/soutenances/periodes', libelle: `Modifier la période de ${code}` },
      };
    case 'salles':
      return estAdmin
        ? {
            texte: 'Ajoutez ou réactivez une salle.',
            lien: { route: '/admin/salles', libelle: 'Gérer les salles' },
          }
        : { texte: "Demandez à l'administrateur d'ajouter ou de réactiver une salle." };
    case 'jures':
      return {
        texte:
          'Ajoutez des jurés autorisés, ou demandez aux jurés sans disponibilité sur la période ' +
          "d'en déclarer.",
        jures: true,
      };
  }
}

/** Les causes démontrées d'abord, puis les autres, dans l'ordre reçu. */
export function trier(nonPlacees: NonPlaceeVue[]): NonPlaceeVue[] {
  const rang = (n: NonPlaceeVue) =>
    n.cause === null ? 2 : n.cause === 'CONCURRENCE' || n.cause === 'PLACE_ENCORE_LIBRE' ? 1 : 0;
  return [...nonPlacees].sort((a, b) => rang(a) - rang(b));
}
