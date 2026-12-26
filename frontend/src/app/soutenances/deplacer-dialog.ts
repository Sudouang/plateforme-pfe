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
import { PlaceCreneau, PlanningApi, SoutenanceVue } from './planning.api';

export interface DonneesDeplacerDialog {
  planningId: number;
  code: string;
  soutenance: SoutenanceVue;
}

/** La place choisie ; le déplacement lui-même est demandé par la page. */
export interface NouvellePlace {
  creneauId: number;
  salleId: number;
}

/**
 * « Déplacer une soutenance » (US-44) : l'équivalent au clavier du glisser-déposer, disponible sur
 * tous les écrans. Le serveur dit pour chaque case si elle est possible, et sinon pourquoi ; le jury
 * est conservé (H-23, règle provisoire à confirmer par l'INSTA).
 */
@Component({
  selector: 'app-deplacer-dialog',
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
  templateUrl: './deplacer-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', './deplacer-dialog.scss'],
})
export class DeplacerDialog implements OnInit {
  private readonly api = inject(PlanningApi);
  private readonly ref = inject(MatDialogRef<DeplacerDialog, NouvellePlace>);
  protected readonly data = inject<DonneesDeplacerDialog>(MAT_DIALOG_DATA);
  protected readonly hhmm = hhmm;

  protected readonly creneaux = signal<PlaceCreneau[] | null>(null);
  protected readonly erreur = signal<string | null>(null);
  /** Clé « créneau-salle » de la case choisie. */
  protected readonly choix = signal<string | null>(null);
  /** Montrer aussi les cases refusées, avec leur raison. */
  protected readonly refusees = signal(false);

  /** Créneaux à afficher : ceux qui ont au moins une case visible. */
  protected readonly visibles = computed(() =>
    (this.creneaux() ?? [])
      .map((c) => ({
        ...c,
        salles: c.salles.filter((s) => this.refusees() || s.possible),
      }))
      .filter((c) => c.salles.length > 0),
  );

  /** Nombre de places où la soutenance peut aller, sans compter sa place actuelle. */
  protected readonly possibles = computed(
    () =>
      (this.creneaux() ?? []).flatMap((c) => c.salles).filter((s) => s.possible && !s.actuelle)
        .length,
  );

  ngOnInit(): void {
    this.api.places(this.data.planningId, this.data.soutenance.id).subscribe({
      next: (p) => this.creneaux.set(p.creneaux),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected cle(creneauId: number, salleId: number): string {
    return `${creneauId}-${salleId}`;
  }

  protected valider(): void {
    const choix = this.choix();
    if (!choix) {
      return;
    }
    const [creneauId, salleId] = choix.split('-').map(Number);
    this.ref.close({ creneauId, salleId });
  }
}
