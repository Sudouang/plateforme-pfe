import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { AuthService } from '../core/auth/auth.service';
import { MAX_MOTIF, STATUTS, Sujet, SujetsApi } from './sujets.api';
import { Etiquette } from '../commun/etiquette';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { Confirmation } from '../commun/confirmation';
import { ComparaisonSujet } from './comparaison-sujet';

/**
 * Fiche d'un sujet (US-14). Son auteur le modifie ou le retire (US-15) et le soumet ; le
 * responsable d'une filière visée le valide ou le refuse avec un motif (US-16).
 * L'identifiant vient de l'URL /sujets/:id. Sections en cartes de la charte : US-67.
 */
@Component({
  selector: 'app-fiche-sujet',
  imports: [
    DatePipe,
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    Etiquette,
    EnTeteCarte,
    ComparaisonSujet,
  ],
  templateUrl: './fiche-sujet.html',
  styleUrls: ['../admin/structure/structure.scss', './sujets.scss', './fiche-sujet.scss'],
})
export class FicheSujet {
  private readonly api = inject(SujetsApi);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly notification = inject(MatSnackBar);
  private readonly confirmation = inject(Confirmation);

  readonly id = input.required<string>();
  protected readonly sujet = signal<Sujet | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly envoi = signal(false);
  protected readonly statuts = STATUTS;
  protected readonly maxMotif = MAX_MOTIF;

  /**
   * L'auteur revient à ses sujets ; un sujet validé ramène au catalogue (US-17) ; sinon, c'est le
   * responsable qui consulte, et il revient à la liste des sujets à valider.
   */
  protected readonly retour = computed(() => {
    const s = this.sujet();
    if (!s || s.auteur.id === this.auth.utilisateur()?.id) {
      return { lien: '/sujets', libelle: 'Mes sujets' };
    }
    return s.statut === 'VALIDE'
      ? { lien: '/catalogue', libelle: 'Catalogue des sujets' }
      : { lien: '/sujets/a-valider', libelle: 'Sujets à valider' };
  });

  protected readonly motif = inject(NonNullableFormBuilder).control('', [
    Validators.required,
    Validators.maxLength(MAX_MOTIF),
    // Des espaces seuls ne font pas un motif.
    Validators.pattern(/\S/),
  ]);

  constructor() {
    // D'un sujet à comparer à l'autre (US-57), le composant reste le même : seule l'adresse change.
    effect((nettoyer) => {
      const id = Number(this.id());
      this.sujet.set(null);
      this.erreur.set(null);
      this.motif.reset();
      const lecture = this.api.consulter(id).subscribe({
        next: (s) => this.sujet.set(s),
        error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
      });
      nettoyer(() => lecture.unsubscribe());
    });
  }

  /** Retire définitivement un brouillon ou un sujet refusé, après confirmation (US-15). */
  protected retirer(s: Sujet): void {
    this.confirmation
      .demander({
        titre: 'Retirer le sujet',
        message: `Retirer définitivement le sujet « ${s.titre} » ? Cette action est irréversible.`,
        action: 'Retirer définitivement',
        danger: true,
      })
      .subscribe((oui) => {
        if (oui) {
          this.supprimer(s);
        }
      });
  }

  private supprimer(s: Sujet): void {
    this.api.retirer(s.id).subscribe({
      next: () => {
        this.notification.open('Sujet retiré.', 'Fermer', { duration: 5000 });
        void this.router.navigate(['/sujets']);
      },
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  /** Envoie le brouillon au responsable de filière ; il n'est plus modifiable ensuite (US-16). */
  protected soumettre(s: Sujet): void {
    this.confirmation
      .demander({
        titre: 'Soumettre le sujet',
        message:
          `Soumettre le sujet « ${s.titre} » au responsable de filière ? ` +
          'Vous ne pourrez plus le modifier tant qu’il n’aura pas été traité.',
        action: 'Soumettre',
      })
      .subscribe((oui) => {
        if (oui) {
          this.agir(this.api.soumettre(s.id), 'Sujet soumis au responsable de filière.');
        }
      });
  }

  protected valider(s: Sujet): void {
    this.agir(this.api.valider(s.id), 'Sujet validé. Son auteur est prévenu par e-mail.');
  }

  protected refuser(s: Sujet): void {
    this.motif.markAsTouched();
    if (this.motif.invalid) {
      return;
    }
    this.agir(
      this.api.refuser(s.id, this.motif.value.trim()),
      'Sujet refusé. Son auteur reçoit le motif par e-mail.',
    );
  }

  private agir(appel: ReturnType<SujetsApi['consulter']>, message: string): void {
    this.envoi.set(true);
    this.erreur.set(null);
    appel.subscribe({
      next: (s) => {
        this.envoi.set(false);
        this.sujet.set(s);
        this.motif.reset();
        this.notification.open(message, 'Fermer', { duration: 5000 });
      },
      error: (e: unknown) => {
        this.envoi.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
