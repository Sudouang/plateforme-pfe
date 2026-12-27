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
import {
  ChoixJure,
  DemandePlacement,
  MembrePropose,
  NonPlaceeVue,
  PlaceCreneau,
  PlanningApi,
  PropositionJury,
  ROLES_JURY,
  RoleRemplacable,
} from './planning.api';

export interface DonneesPlacerDialog {
  planningId: number;
  code: string;
  nonPlacee: NonPlaceeVue;
}

/** Une place libre du jury et la personne qui la tient pour l'instant. */
interface MembreChoisi {
  role: RoleRemplacable;
  utilisateurId: number;
  nom: string;
}

/**
 * « Placer une soutenance » (US-77) : une soutenance non placée reçoit une place de la période, puis
 * le jury que propose la règle du glouton, que l'on peut modifier. Choisir pour un rôle une personne
 * déjà proposée pour un autre échange les deux ; changer de place propose un nouveau jury, qui
 * remplace les choix faits à la main, et l'écran le dit. Le serveur contrôle tout de nouveau au
 * moment du placement (H-25, règle provisoire à confirmer par l'INSTA).
 */
@Component({
  selector: 'app-placer-dialog',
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
  templateUrl: './placer-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', './placer-dialog.scss'],
})
export class PlacerDialog implements OnInit {
  private readonly api = inject(PlanningApi);
  private readonly ref = inject(MatDialogRef<PlacerDialog, DemandePlacement>);
  protected readonly data = inject<DonneesPlacerDialog>(MAT_DIALOG_DATA);
  protected readonly hhmm = hhmm;
  protected readonly roles = ROLES_JURY;

  protected readonly creneaux = signal<PlaceCreneau[] | null>(null);
  protected readonly erreur = signal<string | null>(null);
  /** Clé « créneau-salle » de la place choisie. */
  protected readonly place = signal<string | null>(null);
  /** Montrer aussi les places refusées, avec leur raison. */
  protected readonly refusees = signal(false);

  protected readonly proposition = signal<PropositionJury | null>(null);
  protected readonly erreurJury = signal<string | null>(null);
  /** Les places libres du jury, dans l'ordre du serveur, et qui les tient. */
  protected readonly jury = signal<MembreChoisi[]>([]);
  /** Le jury a été modifié à la main depuis la dernière proposition. */
  private readonly modifie = signal(false);
  /** Rôle dont la liste des jurés est ouverte. */
  protected readonly ouvert = signal<RoleRemplacable | null>(null);
  /** Montrer aussi les jurés refusés, avec leur raison. */
  protected readonly juresRefuses = signal(false);
  /** Ce que l'écran et les lecteurs d'écran disent du jury après chaque changement. */
  protected readonly annonce = signal('');

  protected readonly visibles = computed(() =>
    (this.creneaux() ?? [])
      .map((c) => ({ ...c, salles: c.salles.filter((s) => this.refusees() || s.possible) }))
      .filter((c) => c.salles.length > 0),
  );

  protected readonly possibles = computed(
    () => (this.creneaux() ?? []).flatMap((c) => c.salles).filter((s) => s.possible).length,
  );

  /** L'encadrant interne, qui siège d'office ; null pour un encadrant externe. */
  protected readonly dOffice = computed<MembrePropose | null>(
    () => this.proposition()?.membres.find((m) => m.dOffice) ?? null,
  );

  protected readonly possiblesJury = computed(
    () => this.proposition()?.jures.filter((j) => j.possible) ?? [],
  );

  protected readonly refusesJury = computed(
    () => this.proposition()?.jures.filter((j) => !j.possible) ?? [],
  );

  ngOnInit(): void {
    this.api.placesNonPlacee(this.data.planningId, this.data.nonPlacee.projetId).subscribe({
      next: (p) => this.creneaux.set(p.creneaux),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected cle(creneauId: number, salleId: number): string {
    return `${creneauId}-${salleId}`;
  }

  /** Nouvelle place : le serveur propose un nouveau jury, qui remplace les choix faits à la main. */
  protected choisirPlace(cle: string): void {
    this.place.set(cle);
    const remplaces = this.modifie();
    this.proposition.set(null);
    this.erreurJury.set(null);
    this.ouvert.set(null);
    const [creneauId, salleId] = cle.split('-').map(Number);
    this.api
      .propositionJury(this.data.planningId, this.data.nonPlacee.projetId, creneauId, salleId)
      .subscribe({
        next: (p) => {
          if (this.place() !== cle) {
            return;
          }
          this.proposition.set(p);
          this.jury.set(
            p.membres
              .filter((m) => !m.dOffice)
              .map((m) => ({
                role: m.role as RoleRemplacable,
                utilisateurId: m.utilisateurId,
                nom: m.nom,
              })),
          );
          this.modifie.set(false);
          const composition = this.jury()
            .map((m) => `${this.roles[m.role].toLowerCase()} ${m.nom}`)
            .join(', ');
          this.annonce.set(
            remplaces
              ? 'Nouvelle place : un nouveau jury est proposé et remplace vos choix de jury. ' +
                  `${composition.charAt(0).toUpperCase()}${composition.slice(1)}.`
              : `Jury proposé : ${composition}.`,
          );
        },
        error: (e: unknown) => {
          if (this.place() === cle) {
            this.erreurJury.set(messageErreurApi(e));
          }
        },
      });
  }

  protected basculer(role: RoleRemplacable): void {
    this.ouvert.update((r) => (r === role ? null : role));
  }

  /**
   * Met cette personne au rôle donné. Si elle tient déjà un autre rôle de ce jury, les deux
   * échangent : l'ancien titulaire du rôle prend le sien.
   */
  protected choisirMembre(role: RoleRemplacable, utilisateurId: number): void {
    const actuel = this.jury().find((m) => m.role === role);
    const choisi = this.possiblesJury().find((j) => j.utilisateurId === utilisateurId);
    if (!actuel || !choisi || actuel.utilisateurId === utilisateurId) {
      return;
    }
    const autre = this.jury().find((m) => m.utilisateurId === utilisateurId);
    this.jury.update((liste) =>
      liste.map((m) => {
        if (m.role === role) {
          return { ...m, utilisateurId, nom: choisi.nom };
        }
        if (autre && m.role === autre.role) {
          return { ...m, utilisateurId: actuel.utilisateurId, nom: actuel.nom };
        }
        return m;
      }),
    );
    this.modifie.set(true);
    const libelle = this.roles[role].toLowerCase();
    this.annonce.set(
      autre
        ? `${choisi.nom} devient ${libelle} et ${actuel.nom} ${this.roles[autre.role].toLowerCase()}.`
        : `${choisi.nom} remplace ${actuel.nom} comme ${libelle}.`,
    );
  }

  protected titulaire(role: RoleRemplacable): number | null {
    return this.jury().find((m) => m.role === role)?.utilisateurId ?? null;
  }

  /** Le rôle que tient déjà cette personne dans le jury choisi, s'il en tient un. */
  protected roleDe(j: ChoixJure): RoleRemplacable | null {
    return this.jury().find((m) => m.utilisateurId === j.utilisateurId)?.role ?? null;
  }

  protected valider(): void {
    const p = this.proposition();
    if (!p) {
      return;
    }
    const jury: DemandePlacement['jury'] = {};
    this.jury().forEach((m) => (jury[m.role] = m.utilisateurId));
    this.ref.close({ creneauId: p.creneauId, salleId: p.salleId, jury });
  }
}
