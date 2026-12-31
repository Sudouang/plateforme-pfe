import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { EtatEtiquette, Etiquette } from '../commun/etiquette';
import { Comparaison, SujetProche } from './sujets.api';

/** Montrés d'emblée dans chaque groupe ; les autres s'ouvrent à la demande. */
const MONTRES = 3;

type NomGroupe = keyof Comparaison;

const TITRES: Record<NomGroupe, string> = {
  passes: 'Années passées',
  annee: 'Année en cours',
  fichier: 'Dans ce fichier',
};

/**
 * Les sujets qui ont des mots en commun avec un autre (US-57) : au plus trois par groupe, les plus
 * proches d'abord, l'année en cours à part. Jamais de score : « 9 % » serait lu comme une note.
 */
@Component({
  selector: 'app-sujets-proches',
  imports: [MatButtonModule, RouterLink, Etiquette],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './sujets-proches.html',
  styleUrl: './sujets-proches.scss',
})
export class SujetsProches {
  readonly comparaison = input.required<Comparaison>();
  /** Un lien vers chaque fiche ; sans, dans un dialogue qu'un lien ferait perdre. */
  readonly liens = input(true);
  readonly niveau = input<3 | 4>(3);

  private readonly ouverts = signal<ReadonlySet<NomGroupe>>(new Set());

  protected readonly groupes = computed(() => {
    const c = this.comparaison();
    return (['passes', 'annee', 'fichier'] as const)
      .filter((nom) => c[nom].total > 0)
      .map((nom) => {
        const { total, sujets } = c[nom];
        const ouvert = this.ouverts().has(nom);
        return {
          nom,
          titre: TITRES[nom],
          total,
          recus: sujets.length,
          sujets: ouvert ? sujets : sujets.slice(0, MONTRES),
          ouvert,
          autres: total - MONTRES,
        };
      });
  });

  protected libelleAutres(n: number): string {
    return n > 1 ? `Voir les ${n} autres` : "Voir l'autre sujet";
  }

  protected basculer(nom: NomGroupe): void {
    this.ouverts.update((o) => {
      const suivants = new Set(o);
      if (!suivants.delete(nom)) {
        suivants.add(nom);
      }
      return suivants;
    });
  }

  protected situation(s: SujetProche): { texte: string; etat: EtatEtiquette; icone: string } {
    switch (s.situation) {
      case 'REALISE':
        return { texte: `Déjà réalisé en ${s.annee}`, etat: 'info', icone: 'history' };
      case 'JAMAIS_REALISE':
        return { texte: `Proposé en ${s.annee}, jamais réalisé`, etat: 'neutre', icone: 'event' };
      case 'ATTRIBUE':
        return { texte: `Déjà attribué en ${s.annee}`, etat: 'info', icone: 'group' };
      case 'PROPOSE':
        return { texte: `Validé en ${s.annee}`, etat: 'neutre', icone: 'check' };
      case 'EN_ATTENTE':
        return { texte: 'En attente de décision', etat: 'neutre', icone: 'hourglass_empty' };
      case 'MEME_FICHIER':
        return { texte: `Ligne ${s.ligne} du fichier`, etat: 'neutre', icone: 'table_view' };
    }
  }
}
