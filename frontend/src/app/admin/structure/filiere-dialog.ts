import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { Observable } from 'rxjs';
import { messageErreurApi } from '../messages';
import { Departement, Filiere, LIBELLES_NIVEAUX, Niveau, StructureApi } from './structure.api';

const FORMAT_CODE = /^[A-Za-z0-9-]{1,20}$/;

export interface DonneesFiliereDialog {
  filiere: Filiere | null;
  departements: Departement[];
}

/** Création ou modification d'une filière, avec son responsable. */
@Component({
  selector: 'app-filiere-dialog',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  template: `
    <h2 mat-dialog-title>{{ existante ? 'Modifier la filière' : 'Nouvelle filière' }}</h2>
    <form [formGroup]="formulaire" (ngSubmit)="enregistrer()" novalidate>
      <mat-dialog-content class="champs">
        @if (erreur(); as message) {
          <p class="erreur" role="alert">{{ message }}</p>
        }
        <div class="ligne">
          <mat-form-field appearance="outline" class="court">
            <mat-label>Code</mat-label>
            <input matInput formControlName="code" maxlength="20" />
            @if (formulaire.controls.code.invalid) {
              <mat-error>Code invalide.</mat-error>
            }
          </mat-form-field>
          <mat-form-field appearance="outline">
            <mat-label>Niveau</mat-label>
            <mat-select formControlName="niveau">
              @for (n of niveaux; track n) {
                <mat-option [value]="n">{{ libellesNiveaux[n] }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
        </div>
        <mat-form-field appearance="outline">
          <mat-label>Nom</mat-label>
          <input matInput formControlName="nom" maxlength="150" />
          @if (formulaire.controls.nom.invalid) {
            <mat-error>Saisissez le nom de la filière.</mat-error>
          }
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Département</mat-label>
          <mat-select formControlName="departementId">
            @for (d of departementsChoisissables; track d.id) {
              <mat-option [value]="d.id">{{ d.nom }}</mat-option>
            }
          </mat-select>
          @if (formulaire.controls.departementId.invalid) {
            <mat-error>Choisissez un département.</mat-error>
          }
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Responsable</mat-label>
          <mat-select [formControl]="responsableId">
            <mat-option [value]="null">Aucun pour l'instant</mat-option>
            @for (p of responsables(); track p.id) {
              <mat-option [value]="p.id">{{ p.prenom }} {{ p.nom }}</mat-option>
            }
          </mat-select>
          <mat-hint>Enseignant chargé de valider les sujets de la filière</mat-hint>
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
export class FiliereDialog {
  private readonly api = inject(StructureApi);
  private readonly ref = inject(MatDialogRef<FiliereDialog, Filiere>);
  private readonly donnees = inject<DonneesFiliereDialog>(MAT_DIALOG_DATA);

  protected readonly existante = this.donnees.filiere;
  protected readonly niveaux = Object.keys(LIBELLES_NIVEAUX) as Niveau[];
  protected readonly libellesNiveaux = LIBELLES_NIVEAUX;
  /** Départements actifs, plus celui de la filière modifiée s'il ne l'est plus. */
  protected readonly departementsChoisissables = this.donnees.departements.filter(
    (d) => d.actif || d.id === this.existante?.departementId,
  );
  protected readonly responsables = toSignal(this.api.responsablesPossibles(), { initialValue: [] });

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    code: [this.existante?.code ?? '', [Validators.required, Validators.pattern(FORMAT_CODE)]],
    nom: [this.existante?.nom ?? '', [Validators.required, Validators.maxLength(150)]],
    niveau: [this.existante?.niveau ?? ('LICENCE' as Niveau), Validators.required],
    departementId: [this.existante?.departementId ?? 0, Validators.min(1)],
  });
  protected readonly responsableId = new FormControl<number | null>(this.existante?.responsable?.id ?? null);
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected enregistrer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const demande = { ...this.formulaire.getRawValue(), responsableId: this.responsableId.value };
    const appel: Observable<Filiere> = this.existante
      ? this.api.modifierFiliere(this.existante.id, demande)
      : this.api.creerFiliere(demande);
    this.enCours.set(true);
    appel.subscribe({
      next: (f) => this.ref.close(f),
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
