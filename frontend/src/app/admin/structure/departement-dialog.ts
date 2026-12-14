import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Observable } from 'rxjs';
import { messageErreurApi } from '../messages';
import { Departement, StructureApi } from './structure.api';

const FORMAT_CODE = /^[A-Za-z0-9-]{1,20}$/;

/** Création ou modification d'un département. */
@Component({
  selector: 'app-departement-dialog',
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2 mat-dialog-title>{{ existant ? 'Modifier le département' : 'Nouveau département' }}</h2>
    <form [formGroup]="formulaire" (ngSubmit)="enregistrer()" novalidate>
      <mat-dialog-content class="champs">
        @if (erreur(); as message) {
          <p class="erreur" role="alert">{{ message }}</p>
        }
        <mat-form-field appearance="outline">
          <mat-label>Code</mat-label>
          <input matInput formControlName="code" maxlength="20" />
          <mat-hint>Par exemple GI</mat-hint>
          @if (formulaire.controls.code.invalid) {
            <mat-error>Lettres, chiffres ou tirets, 20 caractères au plus.</mat-error>
          }
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Nom</mat-label>
          <input matInput formControlName="nom" maxlength="150" />
          @if (formulaire.controls.nom.invalid) {
            <mat-error>Saisissez le nom du département.</mat-error>
          }
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button type="submit" [disabled]="enCours()">Enregistrer</button>
      </mat-dialog-actions>
    </form>
  `,
  styleUrl: './dialogues.scss',
})
export class DepartementDialog {
  private readonly api = inject(StructureApi);
  private readonly ref = inject(MatDialogRef<DepartementDialog, Departement>);
  protected readonly existant = inject<Departement | null>(MAT_DIALOG_DATA, { optional: true });

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    code: [this.existant?.code ?? '', [Validators.required, Validators.pattern(FORMAT_CODE)]],
    nom: [this.existant?.nom ?? '', [Validators.required, Validators.maxLength(150)]],
  });
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected enregistrer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const valeur = this.formulaire.getRawValue();
    const appel: Observable<Departement> = this.existant
      ? this.api.modifierDepartement(this.existant.id, valeur)
      : this.api.creerDepartement(valeur);
    this.enCours.set(true);
    appel.subscribe({
      next: (d) => this.ref.close(d),
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
