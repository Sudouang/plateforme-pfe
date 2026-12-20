import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/** Les entrées d'une carte indicateur, pour les tableaux de bord qui en construisent une liste (US-66). */
export interface Indicateur {
  libelle: string;
  valeur: string | number;
  detail: string | null;
  icone: string;
}

/**
 * Carte indicateur (US-64), reprise de la maquette Figma « V2 – unifiée » : un libellé, une valeur
 * mise en avant, un détail facultatif et une icône décorative facultative. Un contenu projeté
 * (une barre de progression, par exemple) s'affiche entre la valeur et le détail.
 *
 *   <app-carte-indicateur libelle="Filières actives" [valeur]="3" icone="account_tree" />
 */
@Component({
  selector: 'app-carte-indicateur',
  imports: [MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="haut">
      <span class="libelle">{{ libelle() }}</span>
      @if (icone(); as nom) {
        <mat-icon aria-hidden="true">{{ nom }}</mat-icon>
      }
    </div>
    <strong class="valeur">{{ valeur() }}</strong>
    <ng-content />
    @if (detail(); as texte) {
      <span class="detail">{{ texte }}</span>
    }
  `,
  styleUrl: './carte-indicateur.scss',
})
export class CarteIndicateur {
  readonly libelle = input.required<string>();
  readonly valeur = input.required<string | number>();
  readonly detail = input<string | null>(null);
  readonly icone = input<string | null>(null);
}
