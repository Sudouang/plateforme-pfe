import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatRadioModule } from '@angular/material/radio';
import { messageErreurApi } from '../admin/messages';
import { COMMENTAIRE_MAX, JalonsApi, LivrableVue, StatutRelecture } from './jalons.api';

export interface DonneesRelecture {
  livrable: LivrableVue;
  jalon: string;
  projet: string;
}

/**
 * Relecture d'une version par l'encadrant (US-29) : « validé » ou « à revoir », ce dernier avec un
 * commentaire obligatoire. Le dialogue se ferme avec la version mise à jour.
 */
@Component({
  selector: 'app-relecture-dialog',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatRadioModule,
  ],
  template: `
    <h2 mat-dialog-title>Relire « {{ donnees.jalon }} »</h2>
    <form [formGroup]="formulaire" (ngSubmit)="enregistrer()" novalidate>
      <mat-dialog-content class="champs">
        <p class="note">
          {{ donnees.projet }} – version {{ donnees.livrable.version }},
          {{ donnees.livrable.nomFichier }}. Les membres du groupe sont prévenus par e-mail.
        </p>
        @if (erreur(); as message) {
          <p class="erreur" role="alert">{{ message }}</p>
        }
        <mat-radio-group formControlName="statut" aria-label="Statut de la version" class="choix">
          <mat-radio-button value="VALIDE">Validé</mat-radio-button>
          <mat-radio-button value="A_REVOIR">À revoir</mat-radio-button>
        </mat-radio-group>
        <mat-form-field appearance="outline">
          <mat-label>Commentaire</mat-label>
          <textarea
            matInput
            formControlName="commentaire"
            rows="5"
            [maxlength]="max"
            placeholder="Ce qui est réussi, ce qu'il faut corriger"
          ></textarea>
          <mat-hint>{{ aRevoir() ? 'Obligatoire pour « à revoir ».' : 'Facultatif.' }}</mat-hint>
          <mat-hint align="end"
            >{{ formulaire.controls.commentaire.value.length }} / {{ max }}</mat-hint
          >
          @if (formulaire.controls.commentaire.invalid) {
            <mat-error>Expliquez ce qu'il faut revoir.</mat-error>
          }
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button type="submit" [disabled]="enCours()">Enregistrer</button>
      </mat-dialog-actions>
    </form>
  `,
  styleUrls: ['../admin/structure/dialogues.scss', './relecture-dialog.scss'],
})
export class RelectureDialog {
  private readonly api = inject(JalonsApi);
  private readonly ref = inject(MatDialogRef<RelectureDialog, LivrableVue>);
  protected readonly donnees = inject<DonneesRelecture>(MAT_DIALOG_DATA);
  protected readonly max = COMMENTAIRE_MAX;

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    statut: [
      (this.donnees.livrable.statut === 'EN_ATTENTE'
        ? 'VALIDE'
        : this.donnees.livrable.statut) as StatutRelecture,
    ],
    commentaire: [this.donnees.livrable.commentaire ?? '', Validators.maxLength(COMMENTAIRE_MAX)],
  });
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected aRevoir(): boolean {
    return this.formulaire.controls.statut.value === 'A_REVOIR';
  }

  protected enregistrer(): void {
    const { statut, commentaire } = this.formulaire.getRawValue();
    const texte = commentaire.trim();
    if (statut === 'A_REVOIR' && !texte) {
      // Des espaces seuls ne font pas un commentaire.
      this.formulaire.controls.commentaire.setErrors({ required: true });
      this.formulaire.controls.commentaire.markAsTouched();
      return;
    }
    if (this.formulaire.invalid) {
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    this.api.relire(this.donnees.livrable.id, statut, texte || null).subscribe({
      next: (l) => this.ref.close(l),
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
