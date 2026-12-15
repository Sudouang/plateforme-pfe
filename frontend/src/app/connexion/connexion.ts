import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AnneeActive } from '../core/annee/annee-active.service';
import { AuthService } from '../core/auth/auth.service';

/** Écran de connexion (US-08, maquette 01). */
@Component({
  selector: 'app-connexion',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressSpinnerModule,
    RouterLink,
  ],
  templateUrl: './connexion.html',
  styleUrl: './connexion.scss',
})
export class Connexion {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
    motDePasse: ['', Validators.required],
  });
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly masquerMotDePasse = signal(true);
  protected readonly annee = inject(AnneeActive).annee;
  protected readonly sessionExpiree = this.route.snapshot.queryParamMap.has('expiree');
  protected readonly motDePasseDefini = this.route.snapshot.queryParamMap.has('mot-de-passe-defini');

  protected seConnecter(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const { email, motDePasse } = this.formulaire.getRawValue();
    this.enCours.set(true);
    this.erreur.set(null);
    this.auth.connexion(email, motDePasse).subscribe({
      next: () => void this.router.navigateByUrl(this.adresseDeRetour()),
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreur(e));
      },
    });
  }

  /** Retour à la page demandée avant la connexion, seulement si c'est une adresse interne. */
  private adresseDeRetour(): string {
    const retour = this.route.snapshot.queryParamMap.get('retour');
    return retour?.startsWith('/') && !retour.startsWith('//') ? retour : '/';
  }
}

function messageErreur(e: unknown): string {
  if (e instanceof HttpErrorResponse) {
    if (e.status === 401) {
      return 'E-mail ou mot de passe incorrect.';
    }
    if (e.status === 0 || e.status >= 500) {
      return 'Le serveur ne répond pas. Réessayez dans un instant.';
    }
  }
  return 'La connexion a échoué. Vérifiez les champs saisis.';
}
