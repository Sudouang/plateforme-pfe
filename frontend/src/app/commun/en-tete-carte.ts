import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/**
 * En-tête d'une carte ou d'une section (US-64), repris de la maquette Figma « V2 – unifiée » :
 * icône facultative, titre (h2 par défaut, h3 avec `niveau`), code de filière et compteur
 * facultatifs, sous-titre, et à droite les actions projetées.
 *
 * `idTitre` donne son identifiant au titre, pour l'aria-labelledby de la section. Un sous-titre
 * qui contient du balisage se projette dans un <span sous-titre>.
 *
 *   <section class="bloc" aria-labelledby="titre-filieres">
 *     <app-en-tete-carte titre="Filières" idTitre="titre-filieres">
 *       <button mat-flat-button>Ajouter</button>
 *     </app-en-tete-carte>
 */
@Component({
  selector: 'app-en-tete-carte',
  imports: [MatIconModule, NgTemplateOutlet],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (icone(); as nom) {
      <mat-icon aria-hidden="true">{{ nom }}</mat-icon>
    }
    <div class="textes">
      @if (niveau() === 3) {
        <h3 class="titre" [id]="idTitre()"><ng-container [ngTemplateOutlet]="contenu" /></h3>
      } @else {
        <h2 class="titre" [id]="idTitre()"><ng-container [ngTemplateOutlet]="contenu" /></h2>
      }
      @if (sousTitre(); as texte) {
        <p class="sous-titre">{{ texte }}</p>
      }
      <div class="sous-titre"><ng-content select="[sous-titre]" /></div>
    </div>
    <div class="actions"><ng-content /></div>

    <ng-template #contenu>
      @if (code(); as c) {
        <span class="code">{{ c }}</span>
      }
      {{ titre() }}
      @if (compteur() !== null) {
        <span class="compteur">{{ compteur() }}</span>
      }
    </ng-template>
  `,
  styleUrl: './en-tete-carte.scss',
})
export class EnTeteCarte {
  readonly titre = input.required<string>();
  readonly idTitre = input<string | null>(null);
  readonly niveau = input<2 | 3>(2);
  readonly code = input<string | null>(null);
  readonly compteur = input<string | number | null>(null);
  readonly sousTitre = input<string | null>(null);
  readonly icone = input<string | null>(null);
}
