import { ChangeDetectionStrategy, Component, booleanAttribute, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/**
 * Affichage d'une liste ou d'une section vide (US-64) : une icône décorative, le message projeté
 * et, s'il y en a une, l'action proposée (lien ou bouton marqué de l'attribut `action`).
 *
 * `compact` retire l'icône et réduit les marges, pour une cellule de tableau ou un menu.
 *
 *   <app-etat-vide icone="event">
 *     Le calendrier des jalons n'est pas encore fixé.
 *     <a action routerLink="/jalons/filieres">Fixer les jalons</a>
 *   </app-etat-vide>
 */
@Component({
  selector: 'app-etat-vide',
  imports: [MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[class.compact]': 'compact()' },
  template: `
    @if (!compact()) {
      <mat-icon aria-hidden="true">{{ icone() }}</mat-icon>
    }
    <p class="message"><ng-content /></p>
    <ng-content select="[action]" />
  `,
  styleUrl: './etat-vide.scss',
})
export class EtatVide {
  readonly icone = input(PAR_DEFAUT.icone);
  readonly compact = input(false, { transform: booleanAttribute });
}

// Écrit sous la forme d'une entrée « icone » pour que scripts/icones.mjs ajoute l'icône à la police.
const PAR_DEFAUT = { icone: 'inbox' };
