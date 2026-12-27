import { DatePipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatRadioModule } from '@angular/material/radio';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { hhmm } from './disponibilites';
import { ChoixJure, PlanningApi, RoleRemplacable, ROLES_JURY, SoutenanceVue } from './planning.api';

export interface DonneesRemplacerJureDialog {
  planningId: number;
  code: string;
  soutenance: SoutenanceVue;
  role: RoleRemplacable;
}

/**
 * « Remplacer un membre du jury » (US-76) : le serveur dit pour chaque juré autorisé actif s'il peut
 * prendre ce rôle, et sinon pourquoi. Un autre membre du même jury échange son rôle avec le membre
 * actuel ; l'encadrant siège d'office (H-24, règle provisoire à confirmer par l'INSTA). Le
 * changement lui-même est demandé par la page.
 */
@Component({
  selector: 'app-remplacer-jure-dialog',
  imports: [
    DatePipe,
    FormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatDialogModule,
    MatIconModule,
    MatRadioModule,
    Chargement,
  ],
  templateUrl: './remplacer-jure-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', './remplacer-jure-dialog.scss'],
})
export class RemplacerJureDialog implements OnInit {
  private readonly api = inject(PlanningApi);
  private readonly ref = inject(MatDialogRef<RemplacerJureDialog, ChoixJure>);
  protected readonly data = inject<DonneesRemplacerJureDialog>(MAT_DIALOG_DATA);
  protected readonly hhmm = hhmm;
  protected readonly roles = ROLES_JURY;
  /** Le rôle en minuscules, dans une phrase. */
  protected readonly libelle = ROLES_JURY[this.data.role].toLowerCase();
  /** « le président », « l'examinateur » : titre du dialogue. */
  protected readonly leRole = (this.data.role === 'EXAMINATEUR' ? "l'" : 'le ') + this.libelle;
  /** « Nouveau président », « Nouvel examinateur » : nom du groupe de boutons radio. */
  protected readonly nouveau =
    (this.data.role === 'EXAMINATEUR' ? 'Nouvel ' : 'Nouveau ') + this.libelle;

  protected readonly jures = signal<ChoixJure[] | null>(null);
  protected readonly actuel = signal('');
  protected readonly erreur = signal<string | null>(null);
  protected readonly choix = signal<number | null>(null);
  /** Montrer aussi les jurés refusés, avec leur raison. */
  protected readonly refuses = signal(false);

  protected readonly visibles = computed(() =>
    (this.jures() ?? []).filter((j) => this.refuses() || j.possible || j.actuel),
  );

  /** Personnes qui peuvent prendre le rôle, échanges compris, sans compter le membre actuel. */
  protected readonly possibles = computed(
    () => (this.jures() ?? []).filter((j) => j.possible && !j.actuel).length,
  );

  ngOnInit(): void {
    const s = this.data.soutenance;
    this.api.choixJury(this.data.planningId, s.id, this.data.role).subscribe({
      next: (c) => {
        this.actuel.set(c.actuel);
        this.jures.set(c.jures);
      },
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  /** « 2 jurys dans ce planning » : la charge de la personne dans cette filière seulement. */
  protected charge(j: ChoixJure): string {
    if (j.jurys === 0) {
      return 'aucun jury dans ce planning';
    }
    return `${j.jurys} jury${j.jurys > 1 ? 's' : ''} dans ce planning`;
  }

  protected valider(): void {
    const choisi = this.jures()?.find((j) => j.utilisateurId === this.choix());
    if (choisi) {
      this.ref.close(choisi);
    }
  }
}
