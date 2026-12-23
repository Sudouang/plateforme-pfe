import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Observable } from 'rxjs';
import { messageErreurApi } from '../messages';
import { Salle, SallesApi } from './salles.api';

/** Garde-fou contre une faute de frappe, identique au serveur ; pas une règle de l'INSTA. */
export const CAPACITE_MAX = 1000;

/** Création ou modification d'une salle (US-38). */
@Component({
  selector: 'app-salle-dialog',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  template: `
    <h2 mat-dialog-title>{{ existante ? 'Modifier la salle' : 'Nouvelle salle' }}</h2>
    <form [formGroup]="formulaire" (ngSubmit)="enregistrer()" novalidate>
      <mat-dialog-content class="champs">
        @if (erreur(); as message) {
          <p class="erreur" role="alert">{{ message }}</p>
        }
        <div class="ligne">
          <mat-form-field appearance="outline">
            <mat-label>Nom</mat-label>
            <input matInput formControlName="nom" maxlength="100" />
            @if (formulaire.controls.nom.invalid) {
              <mat-error>Saisissez le nom de la salle.</mat-error>
            }
          </mat-form-field>
          <mat-form-field appearance="outline" class="court">
            <mat-label>Capacité</mat-label>
            <input matInput type="number" formControlName="capacite" min="1" [max]="capaciteMax" />
            <mat-hint>Places assises</mat-hint>
            @if (formulaire.controls.capacite.invalid) {
              <mat-error>Entre 1 et {{ capaciteMax }} places.</mat-error>
            }
          </mat-form-field>
        </div>
        <mat-form-field appearance="outline">
          <mat-label>Équipement (facultatif)</mat-label>
          <input matInput formControlName="equipement" maxlength="255" />
          <mat-hint>Par exemple : vidéoprojecteur, tableau blanc</mat-hint>
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button type="submit" [disabled]="enCours()">Enregistrer</button>
      </mat-dialog-actions>
    </form>
  `,
  styleUrl: '../structure/dialogues.scss',
})
export class SalleDialog {
  private readonly api = inject(SallesApi);
  private readonly ref = inject(MatDialogRef<SalleDialog, Salle>);
  protected readonly existante = inject<Salle | null>(MAT_DIALOG_DATA, { optional: true });
  protected readonly capaciteMax = CAPACITE_MAX;

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    nom: [this.existante?.nom ?? '', [Validators.required, Validators.maxLength(100)]],
    capacite: [
      this.existante?.capacite ?? 30,
      [Validators.required, Validators.min(1), Validators.max(CAPACITE_MAX)],
    ],
    equipement: [this.existante?.equipement ?? '', Validators.maxLength(255)],
  });
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected enregistrer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const { nom, capacite, equipement } = this.formulaire.getRawValue();
    const demande = { nom, capacite, equipement: equipement.trim() || null };
    const appel: Observable<Salle> = this.existante
      ? this.api.modifier(this.existante.id, demande)
      : this.api.creer(demande);
    this.enCours.set(true);
    appel.subscribe({
      next: (s) => this.ref.close(s),
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
