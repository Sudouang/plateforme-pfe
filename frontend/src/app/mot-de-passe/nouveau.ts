import { Location } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { MotDePasseApi } from './mot-de-passe.api';
import { confirmationIdentique, robustesse } from './robustesse';

/**
 * « Choisir mon mot de passe » (US-09) : page ouverte depuis l'e-mail d'activation ou de
 * réinitialisation. Le jeton est retiré de la barre d'adresse dès la lecture, pour qu'il ne
 * reste ni dans l'historique ni dans un éventuel en-tête Referer.
 */
@Component({
  selector: 'app-nouveau-mot-de-passe',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressSpinnerModule,
    RouterLink,
  ],
  templateUrl: './nouveau.html',
  styleUrl: './mot-de-passe.scss',
})
export class NouveauMotDePasse {
  private readonly api = inject(MotDePasseApi);
  private readonly router = inject(Router);

  private readonly jeton = inject(ActivatedRoute).snapshot.queryParamMap.get('jeton') ?? '';

  protected readonly formulaire = inject(NonNullableFormBuilder).group(
    {
      motDePasse: ['', [Validators.required, robustesse]],
      confirmation: ['', Validators.required],
    },
    { validators: confirmationIdentique },
  );
  protected readonly saisie = toSignal(this.formulaire.controls.motDePasse.valueChanges, {
    initialValue: '',
  });
  protected readonly lienAbsent = !this.jeton;
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly masquer = signal(true);

  constructor() {
    if (this.jeton) {
      inject(Location).replaceState('/mot-de-passe/nouveau');
    }
  }

  protected longueurOk(): boolean {
    const n = this.saisie().length;
    return n >= 10 && n <= 72;
  }

  protected lettreEtChiffreOk(): boolean {
    const v = this.saisie();
    return /\p{L}/u.test(v) && /\d/.test(v);
  }

  protected enregistrer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    this.api.definir(this.jeton, this.formulaire.getRawValue().motDePasse).subscribe({
      next: () =>
        void this.router.navigate(['/connexion'], { queryParams: { 'mot-de-passe-defini': 1 } }),
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
