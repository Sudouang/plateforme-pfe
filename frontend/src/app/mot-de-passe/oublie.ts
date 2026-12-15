import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { MotDePasseApi } from './mot-de-passe.api';

/** « Mot de passe oublié » (US-09) : demande d'un lien de réinitialisation. */
@Component({
  selector: 'app-mot-de-passe-oublie',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressSpinnerModule,
    RouterLink,
  ],
  templateUrl: './oublie.html',
  styleUrl: './mot-de-passe.scss',
})
export class MotDePasseOublie {
  private readonly api = inject(MotDePasseApi);

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
  });
  protected readonly enCours = signal(false);
  protected readonly envoye = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected envoyer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    this.api.demanderReinitialisation(this.formulaire.getRawValue().email).subscribe({
      next: () => {
        this.enCours.set(false);
        this.envoye.set(true);
      },
      error: () => {
        this.enCours.set(false);
        this.erreur.set('Le serveur ne répond pas. Réessayez dans un instant.');
      },
    });
  }
}
