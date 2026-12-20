import { Component, ElementRef, inject, Injector, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { MotDePasseApi } from './mot-de-passe.api';
import { Chargement } from '../commun/chargement';
import { focaliserApresRendu, focaliserPremiereErreur } from '../commun/focus';
import { CadreConnexion } from '../connexion/cadre-connexion';

/**
 * « Mot de passe oublié » (US-09) : demande d'un lien de réinitialisation. Le message affiché
 * ensuite est le même que l'adresse corresponde à un compte ou non, pour ne rien révéler des
 * comptes existants (le serveur répond toujours 202). Cadre et accès au clavier : US-65.
 */
@Component({
  selector: 'app-mot-de-passe-oublie',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    RouterLink,
    Chargement,
    CadreConnexion,
  ],
  templateUrl: './oublie.html',
  styleUrls: ['../connexion/formulaire-connexion.scss'],
})
export class MotDePasseOublie {
  private readonly api = inject(MotDePasseApi);
  private readonly injector = inject(Injector);
  private readonly form = viewChild.required<ElementRef<HTMLFormElement>>('form');
  private readonly alerte = viewChild<ElementRef<HTMLElement>>('alerte');

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
  });
  protected readonly enCours = signal(false);
  protected readonly envoye = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected envoyer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      focaliserPremiereErreur(this.form().nativeElement, this.formulaire);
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
        focaliserApresRendu(this.injector, () => this.alerte()?.nativeElement);
      },
    });
  }
}
