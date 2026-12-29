import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { longueurMotif, MOTIF_MAX, MOTIF_MIN } from '../commun/motif-interne';

/**
 * « Annuler la validation » (US-52) : le jury pourra de nouveau changer ses notes. Le motif est
 * obligatoire et reste interne ; le dialogue le renvoie. Le focus part sur « Garder la validation ».
 */
@Component({
  selector: 'app-annuler-validation-dialog',
  imports: [
    FormsModule,
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './annuler-validation-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', '../soutenances/retirer-dialog.scss'],
})
export class AnnulerValidationDialog {
  private readonly ref = inject(MatDialogRef<AnnulerValidationDialog, string>);
  /** Le titre du projet. */
  protected readonly projet = inject<string>(MAT_DIALOG_DATA);
  protected readonly max = MOTIF_MAX;
  protected readonly min = MOTIF_MIN;
  protected readonly motif = new FormControl('', { nonNullable: true, validators: longueurMotif });
  protected readonly longueur = toSignal(this.motif.valueChanges, { initialValue: '' });

  protected annuler(): void {
    if (this.motif.invalid) {
      this.motif.markAsTouched();
      return;
    }
    this.ref.close(this.motif.value.trim());
  }
}
