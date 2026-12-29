import { ChangeDetectionStrategy, Component } from '@angular/core';
import { lireMenuReduit } from './menu-reduit';

/**
 * Réserve la place du menu et de la barre du haut pendant que la coquille arrive : la page ne saute
 * pas. Sans Material ni entrée de menu, pour rester léger et ne rien montrer d'un autre rôle.
 */
@Component({
  selector: 'app-cadre',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="laterale" [class.reduite]="reduite"></div>
    <div class="page">
      <div class="superieure"></div>
      <div class="contenu"><ng-content /></div>
    </div>
  `,
  styleUrl: './cadre.scss',
})
export class Cadre {
  protected readonly reduite = lireMenuReduit();
}
