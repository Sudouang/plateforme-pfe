import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Observable } from 'rxjs';
import { Chargement } from '../../commun/chargement';
import { EnTeteCarte } from '../../commun/en-tete-carte';
import { messageErreurApi } from '../messages';

export interface ReglageSeuil {
  /** En pour cent, comme les trois autres. */
  seuil: number;
  conseille: number;
  minimum: number;
  maximum: number;
}

const ADRESSE = '/api/admin/seuil-ressemblance';

/** Réglage des sujets à comparer (US-57) : une seule valeur, pour toutes les filières. */
@Component({
  selector: 'app-sujets-a-comparer',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    Chargement,
    EnTeteCarte,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './sujets-a-comparer.html',
  styleUrls: ['../structure/structure.scss', './sujets-a-comparer.scss'],
})
export class SujetsAComparer {
  private readonly http = inject(HttpClient);
  private readonly notification = inject(MatSnackBar);

  protected readonly reglage = signal<ReglageSeuil | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly envoi = signal(false);
  protected readonly seuil = new FormControl<number | null>(null);

  constructor() {
    this.charger();
  }

  protected charger(): void {
    this.suivre(this.http.get<ReglageSeuil>(ADRESSE));
  }

  protected enregistrer(): void {
    this.seuil.markAsTouched();
    if (this.seuil.valid && this.seuil.value !== null) {
      this.regler(this.seuil.value);
    }
  }

  protected regler(seuil: number): void {
    this.suivre(this.http.put<ReglageSeuil>(ADRESSE, { seuil }), `Seuil réglé à ${seuil} %.`);
  }

  private suivre(appel: Observable<ReglageSeuil>, succes?: string): void {
    this.envoi.set(true);
    this.erreur.set(null);
    appel.subscribe({
      next: (r) => {
        this.envoi.set(false);
        this.reglage.set(r);
        this.seuil.setValidators([
          Validators.required,
          Validators.min(r.minimum),
          Validators.max(r.maximum),
          Validators.pattern(/^\d+$/),
        ]);
        this.seuil.reset(r.seuil);
        if (succes) {
          this.notification.open(succes, 'OK', { duration: 5000 });
        }
      },
      error: (e: unknown) => {
        this.envoi.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
