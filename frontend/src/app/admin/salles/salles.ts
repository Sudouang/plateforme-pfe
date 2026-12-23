import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { messageErreurApi } from '../messages';
import { SalleDialog } from './salle-dialog';
import { Salle, SallesApi } from './salles.api';
import { Etiquette } from '../../commun/etiquette';
import { EnTeteCarte } from '../../commun/en-tete-carte';
import { EtatVide } from '../../commun/etat-vide';
import { Chargement } from '../../commun/chargement';
import { Confirmation } from '../../commun/confirmation';
import { ColonneTriable, Tri, trierListe } from '../../commun/colonne-triable';

type ColonneSalle = 'nom' | 'capacite' | 'equipement' | 'statut';

/** Écran « Salles » de l'administrateur (US-38) : salles où les soutenances peuvent avoir lieu. */
@Component({
  selector: 'app-salles',
  imports: [
    MatButtonModule,
    MatIconModule,
    MatTooltipModule,
    Etiquette,
    EnTeteCarte,
    EtatVide,
    Chargement,
    ColonneTriable,
  ],
  templateUrl: './salles.html',
  styleUrl: '../structure/structure.scss',
})
export class Salles implements OnInit {
  private readonly api = inject(SallesApi);
  private readonly dialogue = inject(MatDialog);
  private readonly notification = inject(MatSnackBar);
  private readonly confirmation = inject(Confirmation);

  protected readonly salles = signal<Salle[]>([]);
  protected readonly chargement = signal(true);
  protected readonly erreurChargement = signal<string | null>(null);
  /** Tri fait dans le navigateur : la liste est courte (comme à l'US-69). */
  protected readonly tri = signal<Tri>({ colonne: 'nom', sens: 'asc' });
  protected readonly sallesTriees = computed(() =>
    trierListe(this.salles(), this.tri() as Tri<ColonneSalle>, {
      nom: (s) => s.nom,
      capacite: (s) => s.capacite,
      equipement: (s) => s.equipement ?? '',
      statut: (s) => s.actif,
    }),
  );

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreurChargement.set(null);
    this.api.lister().subscribe({
      next: (s) => {
        this.salles.set(s);
        this.chargement.set(false);
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        this.erreurChargement.set(messageErreurApi(e));
      },
    });
  }

  protected editer(existante: Salle | null = null): void {
    this.dialogue
      .open(SalleDialog, { data: existante })
      .afterClosed()
      .subscribe((s: Salle | undefined) => {
        if (s) {
          this.informer(existante ? 'Salle modifiée.' : `Salle ${s.nom} ajoutée.`);
          this.charger();
        }
      });
  }

  /** Désactiver demande confirmation ; réactiver, non (comme les départements, US-69). */
  protected basculer(s: Salle): void {
    if (!s.actif) {
      this.activer(s);
      return;
    }
    this.confirmation
      .demander({
        titre: 'Désactiver la salle',
        message:
          `Désactiver « ${s.nom} » ? Elle ne sera plus proposée pour les soutenances. ` +
          'Vous pourrez la réactiver plus tard.',
        action: 'Désactiver',
      })
      .subscribe((oui) => {
        if (oui) {
          this.activer(s);
        }
      });
  }

  private activer(s: Salle): void {
    this.api.activer(s.id, !s.actif).subscribe({
      next: () => {
        this.informer(s.actif ? 'Salle désactivée.' : 'Salle réactivée.');
        this.charger();
      },
      error: (e: unknown) => this.informer(messageErreurApi(e)),
    });
  }

  private informer(message: string): void {
    this.notification.open(message, 'Fermer', { duration: 5000 });
  }
}
