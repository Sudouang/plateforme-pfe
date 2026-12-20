import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/** Les cinq états de la charte (US-62), chacun avec son couple texte/fond contrasté. */
export type EtatEtiquette = 'succes' | 'attention' | 'danger' | 'info' | 'neutre';

/**
 * Étiquette d'état (US-64), reprise de la maquette Figma « V2 – unifiée ».
 *
 * Le texte, projeté entre les balises, est toujours visible ; « attention » et « danger » ajoutent
 * une icône, pour que l'état ne repose jamais sur la couleur seule (BNF-07). `icone` remplace
 * l'icône par défaut, ou en ajoute une aux autres états.
 *
 *   <app-etiquette etat="danger">En retard</app-etiquette>
 */
@Component({
  selector: 'app-etiquette',
  imports: [MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[attr.data-etat]': 'etat()' },
  template: `
    @if (iconeAffichee(); as nom) {
      <mat-icon aria-hidden="true">{{ nom }}</mat-icon>
    }
    <ng-content />
  `,
  styleUrl: './etiquette.scss',
})
export class Etiquette {
  readonly etat = input<EtatEtiquette>('neutre');
  readonly icone = input<string | null>(null);

  protected readonly iconeAffichee = computed(
    () => this.icone() ?? PAR_DEFAUT[this.etat()]?.icone ?? null,
  );
}

// Écrit sous la forme d'une entrée « icone » pour que scripts/icones.mjs ajoute ces icônes à la police.
const PAR_DEFAUT: Partial<Record<EtatEtiquette, { icone: string }>> = {
  attention: { icone: 'warning' },
  danger: { icone: 'error' },
};
