import { booleanAttribute, ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_FORM_FIELD_DEFAULT_OPTIONS } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';

/**
 * Barre de filtres de la charte (US-67) : les champs projetés tiennent sur une ligne au-dessus de
 * la liste, suivis du décompte des résultats, annoncé aux lecteurs d'écran, et du bouton « Effacer
 * les filtres » quand un filtre est actif. Sur un écran étroit, les champs passent à la ligne.
 *
 * Les champs projetés prennent l'apparence « outline » : à densité réduite, Material masque le
 * libellé flottant des champs « fill », or un libellé visible est exigé (WCAG 3.3.2).
 *
 *   <form [formGroup]="filtres" aria-label="Filtrer les sujets">
 *     <app-barre-filtres [decompte]="decompte()" [actif]="filtreActif()" (effacer)="reinitialiser()">
 *       <mat-form-field subscriptSizing="dynamic">…</mat-form-field>
 *     </app-barre-filtres>
 *   </form>
 */
@Component({
  selector: 'app-barre-filtres',
  imports: [MatButtonModule, MatIconModule],
  providers: [
    {
      provide: MAT_FORM_FIELD_DEFAULT_OPTIONS,
      useValue: { appearance: 'outline', subscriptSizing: 'dynamic' },
    },
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="champs"><ng-content /></div>
    <div class="bilan">
      <p class="decompte" role="status" aria-live="polite">{{ decompte() }}</p>
      @if (actif()) {
        <button mat-button type="button" class="effacer" (click)="effacer.emit()">
          <mat-icon aria-hidden="true">filter_alt_off</mat-icon>
          Effacer les filtres
        </button>
      }
    </div>
  `,
  styleUrl: './barre-filtres.scss',
})
export class BarreFiltres {
  /** Nombre de résultats en clair, « 12 sujets » ; vide pendant une recherche. */
  readonly decompte = input('');
  readonly actif = input(false, { transform: booleanAttribute });
  readonly effacer = output<void>();
}
