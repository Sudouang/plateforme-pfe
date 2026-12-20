import { ChangeDetectionStrategy, Component, booleanAttribute, input } from '@angular/core';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';

/**
 * Indicateur de chargement (US-64). L'élément porte role="status" : un lecteur d'écran annonce le
 * libellé, et l'animation, purement visuelle, lui est masquée.
 *
 * - `variante` : « cercle » (par défaut) ou « barre », pour un dialogue d'import ;
 * - `compact` : petit cercle, libellé réservé aux lecteurs d'écran (dans un bouton, par exemple).
 *
 *   <app-chargement libelle="Connexion en cours…" compact />
 */
@Component({
  selector: 'app-chargement',
  imports: [MatProgressBarModule, MatProgressSpinnerModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    role: 'status',
    '[class.compact]': 'compact()',
    '[class.barre]': "variante() === 'barre'",
  },
  template: `
    @if (variante() === 'barre') {
      <mat-progress-bar mode="indeterminate" aria-hidden="true" />
    } @else {
      <mat-progress-spinner
        mode="indeterminate"
        [diameter]="compact() ? 20 : 32"
        aria-hidden="true"
      />
    }
    <span class="libelle" [class.cdk-visually-hidden]="compact()">{{ libelle() }}</span>
  `,
  styleUrl: './chargement.scss',
})
export class Chargement {
  readonly libelle = input('Chargement…');
  readonly variante = input<'cercle' | 'barre'>('cercle');
  readonly compact = input(false, { transform: booleanAttribute });
}
