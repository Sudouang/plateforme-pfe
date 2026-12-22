import {
  booleanAttribute,
  ChangeDetectionStrategy,
  Component,
  computed,
  input,
} from '@angular/core';

/**
 * Couleur de remplissage : succès pour un avancement, données pour une comparaison, neutre pour
 * une catégorie à part (« Sans sujet », par exemple ; US-67).
 */
export type TonBarre = 'succes' | 'donnees' | 'neutre';

/**
 * Barre de progression de la charte (US-66), qui remplace les barres recodées dans chaque écran.
 * Elle est annoncée comme une `progressbar` (valeur, maximum, libellé) et, si `texte` est fourni,
 * affiche ce texte à côté : la longueur de la barre ne porte jamais seule l'information (BNF-07).
 * En mode `decoratif`, quand le nombre est déjà écrit juste à côté, elle est cachée aux lecteurs
 * d'écran.
 *
 *   <app-barre-progression [valeur]="2" [max]="5" libelle="Avancement du projet"
 *                          texte="2 jalons validés sur 5" />
 */
@Component({
  selector: 'app-barre-progression',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '[class]': "'ton-' + ton()",
    '[attr.aria-hidden]': 'decoratif() || null',
  },
  template: `
    <div
      class="piste"
      [attr.role]="decoratif() ? null : 'progressbar'"
      [attr.aria-label]="decoratif() ? null : libelle()"
      [attr.aria-valuemin]="decoratif() ? null : 0"
      [attr.aria-valuemax]="decoratif() ? null : max()"
      [attr.aria-valuenow]="decoratif() ? null : valeur()"
      [attr.aria-valuetext]="decoratif() ? null : texte()"
    >
      <span class="rempli" [style.width.%]="part()"></span>
    </div>
    @if (texte(); as t) {
      <span class="texte" aria-hidden="true">{{ t }}</span>
    }
  `,
  styleUrl: './barre-progression.scss',
})
export class BarreProgression {
  readonly valeur = input.required<number>();
  readonly max = input(100);
  /** Nom de la barre pour les lecteurs d'écran ; inutile en mode décoratif. */
  readonly libelle = input<string | null>(null);
  /** Valeur en clair, affichée à côté de la barre et lue à la place du nombre brut. */
  readonly texte = input<string | null>(null);
  readonly ton = input<TonBarre>('succes');
  readonly decoratif = input(false, { transform: booleanAttribute });

  /** Part remplie, en pourcentage, bornée entre 0 et 100 (0 si le maximum est nul). */
  protected readonly part = computed(() => {
    const max = this.max();
    return max <= 0 ? 0 : Math.min(100, Math.max(0, (this.valeur() * 100) / max));
  });
}
