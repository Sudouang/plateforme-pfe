import { DatePipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Annee, AnneeActive } from '../../core/annee/annee-active.service';
import { messageErreurApi } from '../messages';
import { AnneeDialog, anneeSuivante } from './annee-dialog';
import { AnneesApi } from './annees.api';
import { Etiquette } from '../../commun/etiquette';
import { EnTeteCarte } from '../../commun/en-tete-carte';
import { EtatVide } from '../../commun/etat-vide';
import { Chargement } from '../../commun/chargement';
import { Confirmation } from '../../commun/confirmation';
import { ColonneTriable, Tri, trierListe } from '../../commun/colonne-triable';

/** Écran « Années universitaires » de l'administrateur (US-13). */
@Component({
  selector: 'app-annees',
  imports: [
    DatePipe,
    MatButtonModule,
    MatIconModule,
    MatTooltipModule,
    Etiquette,
    EnTeteCarte,
    EtatVide,
    Chargement,
    ColonneTriable,
  ],
  templateUrl: './annees.html',
  styleUrls: ['../structure/structure.scss', './annees.scss'],
})
export class Annees implements OnInit {
  private readonly api = inject(AnneesApi);
  private readonly anneeActive = inject(AnneeActive);
  private readonly dialogue = inject(MatDialog);
  private readonly notification = inject(MatSnackBar);
  private readonly confirmation = inject(Confirmation);

  protected readonly annees = signal<Annee[]>([]);
  protected readonly active = computed(() => this.annees().find((a) => a.active) ?? null);
  /** Tri fait dans le navigateur (US-69) ; par défaut la plus récente d'abord, comme le serveur. */
  protected readonly tri = signal<Tri>({ colonne: 'debut', sens: 'desc' });
  protected readonly anneesTriees = computed(() =>
    trierListe(this.annees(), this.tri() as Tri<'libelle' | 'debut' | 'fin' | 'statut'>, {
      libelle: (a) => a.libelle,
      debut: (a) => a.dateDebut,
      fin: (a) => a.dateFin,
      statut: (a) => a.active,
    }),
  );
  protected readonly chargement = signal(true);
  protected readonly erreurChargement = signal<string | null>(null);

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreurChargement.set(null);
    this.api.lister().subscribe({
      next: (a) => {
        this.annees.set(a);
        this.chargement.set(false);
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        this.erreurChargement.set(messageErreurApi(e));
      },
    });
  }

  protected editer(existante: Annee | null = null): void {
    this.dialogue
      .open(AnneeDialog, {
        data: {
          existante,
          aucuneActive: !this.active(),
          proposition: anneeSuivante(this.annees()),
        },
      })
      .afterClosed()
      .subscribe((a: Annee | undefined) => {
        if (a) {
          this.informer(existante ? 'Année modifiée.' : `Année ${a.libelle} ouverte.`);
          this.apresChangement();
        }
      });
  }

  protected activer(a: Annee): void {
    const actuelle = this.active();
    const message = actuelle
      ? `Rendre ${a.libelle} active ? ${actuelle.libelle} ne le sera plus : les nouveaux sujets, vœux ` +
        `et soutenances seront rattachés à ${a.libelle}.`
      : `Rendre ${a.libelle} active ?`;
    this.confirmation
      .demander({ titre: "Changer d'année active", message, action: 'Rendre active' })
      .subscribe((oui) => {
        if (oui) {
          this.rendreActive(a);
        }
      });
  }

  private rendreActive(a: Annee): void {
    this.api.activer(a.id).subscribe({
      next: () => {
        this.informer(`${a.libelle} est maintenant l'année active.`);
        this.apresChangement();
      },
      error: (e: unknown) => this.informer(messageErreurApi(e)),
    });
  }

  private apresChangement(): void {
    this.charger();
    this.anneeActive.charger();
  }

  private informer(message: string): void {
    this.notification.open(message, 'Fermer', { duration: 5000 });
  }
}
