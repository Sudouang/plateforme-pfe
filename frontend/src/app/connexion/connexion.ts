import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, inject, Injector, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AnneeActive } from '../core/annee/annee-active.service';
import { AuthService } from '../core/auth/auth.service';
import { Chargement } from '../commun/chargement';
import { focaliserApresRendu, focaliserPremiereErreur } from '../commun/focus';
import { CadreConnexion } from './cadre-connexion';

/** Écran de connexion (US-08, maquette 01 ; cadre et accès au clavier : US-65). */
@Component({
  selector: 'app-connexion',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    RouterLink,
    Chargement,
    CadreConnexion,
  ],
  templateUrl: './connexion.html',
  styleUrls: ['./formulaire-connexion.scss', './connexion.scss'],
})
export class Connexion {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly injector = inject(Injector);
  private readonly form = viewChild.required<ElementRef<HTMLFormElement>>('form');
  private readonly alerte = viewChild<ElementRef<HTMLElement>>('alerte');

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
    motDePasse: ['', Validators.required],
  });
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly masquerMotDePasse = signal(true);
  protected readonly annee = inject(AnneeActive).annee;
  protected readonly sessionExpiree = this.route.snapshot.queryParamMap.has('expiree');
  protected readonly motDePasseDefini =
    this.route.snapshot.queryParamMap.has('mot-de-passe-defini');

  protected seConnecter(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      focaliserPremiereErreur(this.form().nativeElement, this.formulaire);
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
        focaliserApresRendu(this.injector, () => this.alerte()?.nativeElement);
      },
    });
  }

  /**
   * Retour à la page demandée avant la connexion, seulement si c'est une adresse interne. Les gardes
   * des routes vérifient ensuite le rôle : une page interdite ramène à l'accueil.
   */
  private adresseDeRetour(): string {
    const retour = this.route.snapshot.queryParamMap.get('retour');
    return retour && estInterne(retour) ? retour : '/';
  }
}

/** L'adresse est lue comme le ferait le navigateur : « //site », « /\site » ou « /.//site » sont refusées. */
function estInterne(adresse: string): boolean {
  if (!adresse.startsWith('/') || !URL.canParse(adresse, location.origin)) {
    return false;
  }
  const url = new URL(adresse, location.origin);
  return url.origin === location.origin && !url.pathname.startsWith('//');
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
