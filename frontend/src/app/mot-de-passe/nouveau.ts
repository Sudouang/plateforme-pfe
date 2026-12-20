import { Location } from '@angular/common';
import { Component, ElementRef, inject, Injector, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { MotDePasseApi } from './mot-de-passe.api';
import { ConfirmationEnErreur, confirmationIdentique, robustesse } from './robustesse';
import { Chargement } from '../commun/chargement';
import { focaliserApresRendu, focaliserPremiereErreur } from '../commun/focus';
import { CadreConnexion } from '../connexion/cadre-connexion';

/**
 * « Choisir mon mot de passe » (US-09) : page ouverte depuis l'e-mail d'activation ou de
 * réinitialisation. Le jeton est retiré de la barre d'adresse dès la lecture, pour qu'il ne
 * reste ni dans l'historique ni dans un éventuel en-tête Referer. Cadre, erreurs sous les champs
 * et accès au clavier : US-65.
 */
@Component({
  selector: 'app-nouveau-mot-de-passe',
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
  templateUrl: './nouveau.html',
  styleUrls: ['../connexion/formulaire-connexion.scss', './mot-de-passe.scss'],
})
export class NouveauMotDePasse {
  private readonly api = inject(MotDePasseApi);
  private readonly router = inject(Router);
  private readonly injector = inject(Injector);
  private readonly form = viewChild.required<ElementRef<HTMLFormElement>>('form');
  private readonly alerte = viewChild<ElementRef<HTMLElement>>('alerte');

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
  protected readonly confirmationEnErreur = new ConfirmationEnErreur();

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

  /** Texte lu par un lecteur d'écran après chaque règle : la coche seule ne suffit pas. */
  protected etatRegle(respectee: boolean): string {
    return respectee ? 'respectée' : 'non respectée';
  }

  protected enregistrer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      focaliserPremiereErreur(this.form().nativeElement, this.formulaire);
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
        focaliserApresRendu(this.injector, () => this.alerte()?.nativeElement);
      },
    });
  }
}
