import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { Confirmation } from '../commun/confirmation';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { Etiquette } from '../commun/etiquette';
import { ReprendreDialog } from './reprendre-dialog';
import { AReprendre, Repris, Reprises as ListeReprises, ReprisesApi } from './reprises.api';

/**
 * « Projets repris » (US-80) : le responsable de filière ou l'administrateur reprend dans l'année active
 * un projet qui n'a pas été soutenu, et peut annuler une reprise tant que personne n'a travaillé dessus.
 */
@Component({
  selector: 'app-reprises',
  imports: [DatePipe, MatButtonModule, MatIconModule, Chargement, EnTeteCarte, EtatVide, Etiquette],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './reprises.html',
  styleUrls: ['../admin/structure/structure.scss', './reprises.scss'],
})
export class Reprises implements OnInit {
  private readonly api = inject(ReprisesApi);
  private readonly dialogue = inject(MatDialog);
  private readonly confirmation = inject(Confirmation);
  private readonly notification = inject(MatSnackBar);

  protected readonly liste = signal<ListeReprises | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.liste().subscribe({
      next: (l) => this.liste.set(l),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected reprendre(p: AReprendre): void {
    this.dialogue
      .open<ReprendreDialog, number, ListeReprises>(ReprendreDialog, {
        data: p.projetId,
        width: 'min(620px, calc(100vw - 32px))',
        maxWidth: '100vw',
      })
      .afterClosed()
      .subscribe((l) => {
        if (l) {
          this.liste.set(l);
          this.notification.open(`« ${p.titre} » est repris en ${l.annee}.`, 'OK', {
            duration: 6000,
          });
        }
      });
  }

  protected annuler(p: Repris): void {
    this.confirmation
      .demander({
        titre: 'Annuler la reprise',
        message:
          `« ${p.titre} » (${p.etudiants.join(' et ')}) ne sera plus un projet de cette année. ` +
          `Le projet de ${p.anneeOrigine} reste inchangé et pourra être repris de nouveau. ` +
          'Les vœux et les invitations supprimés par la reprise ne reviennent pas. ' +
          "Les étudiants et l'encadrant seront prévenus.",
        action: "Confirmer l'annulation",
        danger: true,
      })
      .subscribe((oui) => {
        if (!oui) {
          return;
        }
        this.enCours.set(true);
        this.erreur.set(null);
        this.api.annuler(p.projetId).subscribe({
          next: (l) => {
            this.enCours.set(false);
            this.liste.set(l);
            this.notification.open('La reprise est annulée.', 'OK', { duration: 6000 });
          },
          error: (e: unknown) => {
            this.enCours.set(false);
            this.erreur.set(messageErreurApi(e));
          },
        });
      });
  }
}
