import { Component, inject, signal } from '@angular/core';
import { FormArray, NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { messageErreurApi } from '../admin/messages';
import {
  DemandeReunion,
  LIBELLE_MAX,
  ReunionsApi,
  ReunionVue,
  RESUME_MAX,
  TACHES_MAX,
} from './reunions.api';

export interface DonneesReunion {
  projetId: number;
  projet: string;
  debutAnnee: string;
  finAnnee: string;
  /** Absente pour une nouvelle réunion. */
  reunion?: ReunionVue;
}

/** Date du jour, heure locale, au format aaaa-mm-jj. */
export function aujourdhui(maintenant: Date = new Date()): string {
  const m = String(maintenant.getMonth() + 1).padStart(2, '0');
  const j = String(maintenant.getDate()).padStart(2, '0');
  return `${maintenant.getFullYear()}-${m}-${j}`;
}

/**
 * Compte rendu d'une réunion (US-30), saisi ou corrigé par l'encadrant : date, résumé et tâches
 * à échéance facultative. Les tâches gardées conservent leur état « faite ». Le dialogue se ferme
 * avec la réunion enregistrée.
 */
@Component({
  selector: 'app-reunion-dialog',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
  ],
  template: `
    <h2 mat-dialog-title>
      {{ donnees.reunion ? 'Corriger le compte rendu' : 'Consigner une réunion' }}
    </h2>
    <form [formGroup]="formulaire" (ngSubmit)="enregistrer()" novalidate>
      <mat-dialog-content class="champs">
        <p class="note">
          {{ donnees.projet }}.
          @if (donnees.reunion) {
            Les tâches gardées conservent leur état ; aucun e-mail n'est renvoyé.
          } @else {
            Les membres du groupe reçoivent le compte rendu par e-mail.
          }
        </p>
        @if (erreur(); as message) {
          <p class="erreur" role="alert">{{ message }}</p>
        }
        <mat-form-field appearance="outline" class="date">
          <mat-label>Date de la réunion</mat-label>
          <input
            matInput
            type="date"
            formControlName="date"
            [min]="donnees.debutAnnee"
            [max]="aujourdhui"
          />
          @if (formulaire.controls.date.invalid) {
            <mat-error>Indiquez la date de la réunion.</mat-error>
          }
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Résumé et décisions</mat-label>
          <textarea
            matInput
            formControlName="resume"
            rows="6"
            [maxlength]="resumeMax"
            placeholder="Points abordés, décisions prises"
          ></textarea>
          <mat-hint align="end"
            >{{ formulaire.controls.resume.value.length }} / {{ resumeMax }}</mat-hint
          >
          @if (formulaire.controls.resume.invalid) {
            <mat-error>Résumez la réunion.</mat-error>
          }
        </mat-form-field>

        <fieldset class="taches" formArrayName="taches">
          <legend>Tâches ({{ taches.length }} / {{ tachesMax }})</legend>
          @for (t of taches.controls; track t; let i = $index) {
            <div class="tache" [formGroupName]="i">
              <mat-form-field appearance="outline" class="libelle">
                <mat-label>Tâche {{ i + 1 }}</mat-label>
                <input matInput formControlName="libelle" [maxlength]="libelleMax" />
                @if (t.controls.libelle.invalid) {
                  <mat-error>Décrivez la tâche.</mat-error>
                }
              </mat-form-field>
              <mat-form-field appearance="outline" class="echeance">
                <mat-label>Échéance (facultative)</mat-label>
                <input
                  matInput
                  type="date"
                  formControlName="echeance"
                  [min]="formulaire.controls.date.value || donnees.debutAnnee"
                  [max]="donnees.finAnnee"
                />
              </mat-form-field>
              <button
                mat-icon-button
                type="button"
                (click)="retirer(i)"
                [attr.aria-label]="'Retirer la tâche ' + (i + 1)"
              >
                <mat-icon>delete</mat-icon>
              </button>
            </div>
          } @empty {
            <p class="note">Aucune tâche : ajoutez celles décidées pendant la réunion.</p>
          }
          <button
            mat-stroked-button
            type="button"
            class="ajouter"
            (click)="ajouter()"
            [disabled]="taches.length >= tachesMax"
          >
            <mat-icon>add</mat-icon> Ajouter une tâche
          </button>
        </fieldset>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button type="submit" [disabled]="enCours()">Enregistrer</button>
      </mat-dialog-actions>
    </form>
  `,
  styleUrls: ['../admin/structure/dialogues.scss', './reunion-dialog.scss'],
})
export class ReunionDialog {
  private readonly api = inject(ReunionsApi);
  private readonly ref = inject(MatDialogRef<ReunionDialog, ReunionVue>);
  private readonly fb = inject(NonNullableFormBuilder);
  protected readonly donnees = inject<DonneesReunion>(MAT_DIALOG_DATA);
  protected readonly aujourdhui = aujourdhui();
  protected readonly resumeMax = RESUME_MAX;
  protected readonly libelleMax = LIBELLE_MAX;
  protected readonly tachesMax = TACHES_MAX;

  protected readonly formulaire = this.fb.group({
    date: [this.donnees.reunion?.date ?? this.aujourdhui, Validators.required],
    resume: [
      this.donnees.reunion?.resume ?? '',
      [Validators.required, Validators.maxLength(RESUME_MAX)],
    ],
    taches: this.fb.array(
      (this.donnees.reunion?.taches ?? []).map((t) => this.ligne(t.id, t.libelle, t.echeance)),
    ),
  });
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected get taches(): FormArray<ReturnType<ReunionDialog['ligne']>> {
    return this.formulaire.controls.taches;
  }

  private ligne(id: number | null, libelle: string, echeance: string | null) {
    return this.fb.group({
      id: [id as number | null],
      libelle: [libelle, [Validators.required, Validators.maxLength(LIBELLE_MAX)]],
      echeance: [echeance ?? ''],
    });
  }

  protected ajouter(): void {
    if (this.taches.length < TACHES_MAX) {
      this.taches.push(this.ligne(null, '', null));
    }
  }

  protected retirer(i: number): void {
    this.taches.removeAt(i);
  }

  protected enregistrer(): void {
    // Des espaces seuls ne font ni un résumé ni une tâche.
    this.vider(this.formulaire.controls.resume);
    this.taches.controls.forEach((t) => this.vider(t.controls.libelle));
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const v = this.formulaire.getRawValue();
    const demande: DemandeReunion = {
      date: v.date,
      resume: v.resume.trim(),
      taches: v.taches.map((t) => ({
        id: t.id,
        libelle: t.libelle.trim(),
        echeance: t.echeance || null,
      })),
    };
    this.enCours.set(true);
    this.erreur.set(null);
    const envoi = this.donnees.reunion
      ? this.api.corriger(this.donnees.reunion.id, demande)
      : this.api.consigner(this.donnees.projetId, demande);
    envoi.subscribe({
      next: (r) => this.ref.close(r),
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  private vider(champ: { value: string; setValue(v: string): void }): void {
    if (!champ.value.trim()) {
      champ.setValue('');
    }
  }
}
