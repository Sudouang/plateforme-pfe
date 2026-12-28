import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormControl,
  FormsModule,
  ReactiveFormsModule,
  ValidationErrors,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { ApercuRetrait, PlanningApi } from './planning.api';

export interface DonneesRetirerDialog {
  planningId: number;
  code: string;
}

/** Ce que renvoie le dialogue quand le retrait est confirmé. */
export interface ResultatRetirerDialog {
  version: number;
  motif: string;
}

/** Bornes du motif, les mêmes que celles du serveur (H-28). */
export const MOTIF_MIN = 10;
export const MOTIF_MAX = 500;

/** Le motif compte de 10 à 500 caractères, espaces du début et de la fin non comptés. */
function longueurMotif(c: AbstractControl<string>): ValidationErrors | null {
  const n = (c.value ?? '').trim().length;
  return n < MOTIF_MIN ? { court: n } : n > MOTIF_MAX ? { long: n } : null;
}

/**
 * « Retirer la publication » (US-79, H-28, règle provisoire à confirmer par l'INSTA) : le serveur dit
 * si le retrait est encore possible et combien de personnes recevront l'avis automatique. Le motif
 * est obligatoire et reste interne. Le focus part sur « Annuler » : rien ne se fait sans un choix
 * explicite.
 */
@Component({
  selector: 'app-retirer-dialog',
  imports: [
    DatePipe,
    FormsModule,
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    Chargement,
  ],
  templateUrl: './retirer-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', './retirer-dialog.scss'],
})
export class RetirerDialog implements OnInit {
  private readonly api = inject(PlanningApi);
  private readonly ref = inject(MatDialogRef<RetirerDialog, ResultatRetirerDialog>);
  protected readonly data = inject<DonneesRetirerDialog>(MAT_DIALOG_DATA);
  protected readonly max = MOTIF_MAX;
  protected readonly min = MOTIF_MIN;

  protected readonly apercu = signal<ApercuRetrait | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly motif = new FormControl('', { nonNullable: true, validators: longueurMotif });
  protected readonly longueur = toSignal(this.motif.valueChanges, { initialValue: '' });

  ngOnInit(): void {
    this.api.apercuRetrait(this.data.planningId).subscribe({
      next: (a) => this.apercu.set(a),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  /** Qui sera prévenu, en une phrase ; « personne » se dit aussi. */
  protected prevenus(a: ApercuRetrait): string {
    if (!a.convocationsEnvoyees) {
      return 'Les convocations de cette publication n’ont pas été envoyées : personne ne sera prévenu.';
    }
    if (a.aPrevenir === 0) {
      return 'Personne ne sera prévenu : aucune personne convoquée n’a encore un compte actif.';
    }
    if (a.aPrevenir === 1) {
      return (
        '1 personne convoquée recevra automatiquement un e-mail et une notification : sa ' +
        'convocation n’est plus valable ; si elle est toujours concernée après la correction, elle ' +
        'en recevra une nouvelle.'
      );
    }
    return (
      `${a.aPrevenir} personnes convoquées recevront automatiquement un e-mail et une notification : ` +
      'leur convocation n’est plus valable ; si elles sont toujours concernées après la correction, ' +
      'elles en recevront une nouvelle.'
    );
  }

  protected retirer(): void {
    const a = this.apercu();
    if (!a || a.refus || this.motif.invalid) {
      this.motif.markAsTouched();
      return;
    }
    this.ref.close({ version: a.version, motif: this.motif.value.trim() });
  }
}
