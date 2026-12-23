import { Component, inject, signal } from '@angular/core';
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Observable } from 'rxjs';
import { Annee } from '../../core/annee/annee-active.service';
import { messageErreurApi } from '../messages';
import { AnneesApi } from './annees.api';

/** « 2025-2026 » : deux années qui se suivent (même règle que le serveur). */
function libelleValide(c: AbstractControl): ValidationErrors | null {
  const m = /^(\d{4})-(\d{4})$/.exec(String(c.value ?? '').trim());
  return m && Number(m[2]) === Number(m[1]) + 1 ? null : { libelle: true };
}

function datesOrdonnees(g: AbstractControl): ValidationErrors | null {
  const debut = g.get('dateDebut')?.value;
  const fin = g.get('dateFin')?.value;
  return debut && fin && fin <= debut ? { ordre: true } : null;
}

/** Proposition pour une nouvelle année : celle qui suit la plus récente, d'octobre à juillet. */
export function anneeSuivante(annees: Annee[]): {
  libelle: string;
  dateDebut: string;
  dateFin: string;
} {
  const derniere = annees.map((a) => Number(a.libelle.slice(0, 4))).sort((a, b) => b - a)[0];
  const premiere = derniere ? derniere + 1 : new Date().getFullYear();
  return {
    libelle: `${premiere}-${premiere + 1}`,
    dateDebut: `${premiere}-10-01`,
    dateFin: `${premiere + 1}-07-31`,
  };
}

/** Création ou modification d'une année universitaire. */
@Component({
  selector: 'app-annee-dialog',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  template: `
    <h2 mat-dialog-title>
      {{ donnees.existante ? "Modifier l'année" : 'Ouvrir une année universitaire' }}
    </h2>
    <form [formGroup]="formulaire" (ngSubmit)="enregistrer()" novalidate>
      <mat-dialog-content class="champs">
        @if (erreur(); as message) {
          <p class="erreur" role="alert">{{ message }}</p>
        }
        <mat-form-field appearance="outline">
          <mat-label>Année</mat-label>
          <input matInput formControlName="libelle" maxlength="9" />
          <mat-hint>Par exemple 2025-2026</mat-hint>
          @if (formulaire.controls.libelle.invalid) {
            <mat-error>Deux années qui se suivent, par exemple 2025-2026.</mat-error>
          }
        </mat-form-field>
        <div class="ligne">
          <mat-form-field appearance="outline">
            <mat-label>Début</mat-label>
            <input matInput type="date" formControlName="dateDebut" />
            @if (formulaire.controls.dateDebut.invalid) {
              <mat-error>Choisissez la date de début.</mat-error>
            }
          </mat-form-field>
          <mat-form-field appearance="outline">
            <mat-label>Fin</mat-label>
            <input matInput type="date" formControlName="dateFin" />
            @if (formulaire.controls.dateFin.invalid) {
              <mat-error>Choisissez la date de fin.</mat-error>
            }
          </mat-form-field>
        </div>
        @if (formulaire.hasError('ordre')) {
          <p class="erreur" role="alert">La date de fin doit suivre la date de début.</p>
        }
        @if (!donnees.existante) {
          @if (donnees.aucuneActive) {
            <p class="note">Aucune année n'est active : celle-ci le deviendra.</p>
          } @else {
            <p class="note">Elle restera inactive jusqu'à ce que vous la rendiez active.</p>
          }
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button type="submit" [disabled]="enCours()">Enregistrer</button>
      </mat-dialog-actions>
    </form>
  `,
  styleUrl: '../structure/dialogues.scss',
})
export class AnneeDialog {
  private readonly api = inject(AnneesApi);
  private readonly ref = inject(MatDialogRef<AnneeDialog, Annee>);
  protected readonly donnees = inject<{
    existante: Annee | null;
    aucuneActive: boolean;
    proposition: Omit<Annee, 'id' | 'active'>;
  }>(MAT_DIALOG_DATA);

  private readonly depart = this.donnees.existante ?? this.donnees.proposition;
  protected readonly formulaire = inject(NonNullableFormBuilder).group(
    {
      libelle: [this.depart.libelle, [Validators.required, libelleValide]],
      dateDebut: [this.depart.dateDebut, Validators.required],
      dateFin: [this.depart.dateFin, Validators.required],
    },
    { validators: datesOrdonnees },
  );
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected enregistrer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const valeur = {
      ...this.formulaire.getRawValue(),
      libelle: this.formulaire.controls.libelle.value.trim(),
    };
    const appel: Observable<Annee> = this.donnees.existante
      ? this.api.modifier(this.donnees.existante.id, valeur)
      : this.api.creer(valeur);
    this.enCours.set(true);
    this.erreur.set(null);
    appel.subscribe({
      next: (a) => this.ref.close(a),
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
