import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { DemandeConfirmation } from './confirmation';

/**
 * Dialogue ouvert par le service `Confirmation` (US-69), jamais directement. Le focus part sur
 * « Annuler », et Échap ou un clic à côté annulent : rien ne se fait sans un choix explicite.
 */
@Component({
  selector: 'app-confirmation-dialog',
  imports: [MatButtonModule, MatDialogModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>{{ demande.titre }}</h2>
    <mat-dialog-content>
      <p class="message">{{ demande.message }}</p>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" class="annuler" [mat-dialog-close]="false">Annuler</button>
      <button
        mat-flat-button
        type="button"
        class="confirmer"
        [class.danger]="demande.danger"
        [mat-dialog-close]="true"
      >
        {{ demande.action }}
      </button>
    </mat-dialog-actions>
  `,
  styles: `
    .message {
      margin: 0;
      white-space: pre-line;
    }

    // Le danger se lit dans le libellé du bouton (« Supprimer », « Retirer ») ; la couleur s'y ajoute.
    .confirmer.danger {
      --mat-button-filled-container-color: var(--pfe-danger);
      --mat-button-filled-label-text-color: var(--pfe-surface-carte);
    }
  `,
})
export class ConfirmationDialog {
  protected readonly demande = inject<DemandeConfirmation>(MAT_DIALOG_DATA);
}
