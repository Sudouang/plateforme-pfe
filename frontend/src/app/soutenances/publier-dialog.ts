import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { hhmm } from './disponibilites';
import { ControlesPublication, PlanningApi } from './planning.api';

export interface DonneesPublierDialog {
  planningId: number;
  code: string;
}

/**
 * Ce que renvoie le dialogue : publier, avec la version vérifiée et les non placées confirmées, ou
 * aller à la soutenance d'un blocage pour la corriger.
 */
export type ResultatPublierDialog =
  | { action: 'publier'; version: number; nonPlaceesConfirmees: number[] }
  | { action: 'aller'; soutenanceId: number };

/**
 * « Publier le planning » (US-45) : le serveur vérifie le brouillon avec les données du moment.
 * Chaque blocage est donné avec sa raison et ce que l'utilisateur peut faire ; tant qu'il en reste,
 * la publication n'est pas proposée. Les soutenances non placées sont comptées et nommées, et la
 * publication demande de les confirmer (H-26, règle provisoire à confirmer par l'INSTA). Le serveur
 * refait tous les contrôles au moment de publier.
 */
@Component({
  selector: 'app-publier-dialog',
  imports: [
    DatePipe,
    FormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatDialogModule,
    MatIconModule,
    Chargement,
  ],
  templateUrl: './publier-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', './publier-dialog.scss'],
})
export class PublierDialog implements OnInit {
  private readonly api = inject(PlanningApi);
  private readonly ref = inject(MatDialogRef<PublierDialog, ResultatPublierDialog>);
  protected readonly data = inject<DonneesPublierDialog>(MAT_DIALOG_DATA);
  protected readonly hhmm = hhmm;

  protected readonly controles = signal<ControlesPublication | null>(null);
  protected readonly erreur = signal<string | null>(null);
  /** L'utilisateur confirme publier sans les soutenances non placées. */
  protected readonly confirme = signal(false);

  ngOnInit(): void {
    this.api.controlesPublication(this.data.planningId).subscribe({
      next: (c) => this.controles.set(c),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  /** Rien ne peut être publié : il reste un blocage, ou aucune soutenance n'est placée. */
  protected bloque(): boolean {
    const c = this.controles();
    return c !== null && (c.blocages.length > 0 || c.soutenances === 0);
  }

  /** La publication est proposée : rien ne bloque, et les non placées sont confirmées s'il y en a. */
  protected publiable(c: ControlesPublication): boolean {
    return !this.bloque() && (c.nonPlacees.length === 0 || this.confirme());
  }

  protected aller(soutenanceId: number): void {
    this.ref.close({ action: 'aller', soutenanceId });
  }

  protected publier(): void {
    const c = this.controles();
    if (!c || !this.publiable(c)) {
      return;
    }
    this.ref.close({
      action: 'publier',
      version: c.version,
      nonPlaceesConfirmees: c.nonPlacees.map((n) => n.projetId),
    });
  }
}
