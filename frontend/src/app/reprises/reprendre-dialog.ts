import {
  ChangeDetectionStrategy,
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  OnInit,
  signal,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatSelectModule } from '@angular/material/select';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { focaliserApresRendu } from '../commun/focus';
import { PointsAConfirmer } from './points-a-confirmer';
import {
  ConfirmationReprise,
  libelleEncadrant,
  PreparationReprise,
  Reprises,
  ReprisesApi,
} from './reprises.api';

/**
 * « Reprendre le projet » (US-80) : choisir les étudiants qui reviennent et, si l'encadrant est parti, son
 * remplaçant. Le dialogue dit ce que la reprise supprime et ce qu'elle change pour le planning. Une
 * confirmation ne vaut que pour les points affichés : elle s'efface dès qu'ils changent.
 */
@Component({
  selector: 'app-reprendre-dialog',
  imports: [
    MatButtonModule,
    MatCheckboxModule,
    MatDialogModule,
    MatFormFieldModule,
    MatIconModule,
    MatSelectModule,
    Chargement,
    PointsAConfirmer,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './reprendre-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', './reprendre-dialog.scss'],
})
export class ReprendreDialog implements OnInit {
  private readonly api = inject(ReprisesApi);
  private readonly injector = inject(Injector);
  private readonly ref = inject(MatDialogRef<ReprendreDialog, Reprises>);
  private readonly projetId = inject<number>(MAT_DIALOG_DATA);
  private readonly alerte = viewChild<ElementRef<HTMLElement>>('alerte');

  protected readonly preparation = signal<PreparationReprise | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly choisis = signal<ReadonlySet<number>>(new Set());
  protected readonly encadrantId = signal<number | null>(null);
  /** Chaque relecture de la situation redemande la confirmation. */
  protected readonly lecture = signal(0);
  private readonly points = viewChild(PointsAConfirmer);

  protected readonly encadrant = computed(() => {
    const p = this.preparation();
    return p?.encadrantParti
      ? p.encadrants.find((e) => e.id === this.encadrantId())
      : p?.encadrants[0];
  });
  protected readonly aConfirmer = computed<ConfirmationReprise[]>(() => {
    const p = this.preparation();
    if (!p) {
      return [];
    }
    const membres = p.membres.filter((m) => this.choisis().has(m.id)).map((m) => m.confirmation);
    return [...p.confirmations, ...membres, this.encadrant()?.confirmation].filter(
      (c): c is ConfirmationReprise => !!c,
    );
  });
  protected readonly possible = computed(() => {
    const p = this.preparation();
    return !!p && p.refus === null && p.membres.some((m) => m.refus === null);
  });
  protected readonly pret = computed(
    () =>
      this.possible() &&
      this.choisis().size > 0 &&
      !!this.encadrant() &&
      !!this.points()?.confirme(),
  );

  ngOnInit(): void {
    this.charger();
  }

  protected basculer(id: number, coche: boolean): void {
    const p = this.preparation();
    if (p?.ensemble) {
      // Déjà en binôme cette année : l'un ne reprend pas le projet sans l'autre.
      this.choisis.set(new Set(coche ? p.membres.map((m) => m.id) : []));
      return;
    }
    const suivants = new Set(this.choisis());
    if (coche) {
      suivants.add(id);
    } else {
      suivants.delete(id);
    }
    this.choisis.set(suivants);
  }

  protected readonly libelle = libelleEncadrant;

  protected reprendre(): void {
    const p = this.preparation();
    if (!p || !this.pret() || this.enCours()) {
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    this.api
      .reprendre(this.projetId, {
        etudiants: [...this.choisis()],
        encadrantId: p.encadrantParti ? this.encadrantId() : null,
        confirmations: this.aConfirmer().map((c) => c.code),
      })
      .subscribe({
        next: (l) => this.ref.close(l),
        error: (e: unknown) => {
          this.enCours.set(false);
          this.erreur.set(messageErreurApi(e));
          // Le message est en haut, le bouton en bas : le focus fait défiler jusqu'au message.
          focaliserApresRendu(this.injector, () => this.alerte()?.nativeElement);
          this.charger();
        },
      });
  }

  /** Relu aussi après un refus : l'utilisateur confirme toujours ce qu'il a sous les yeux. */
  private charger(): void {
    const premiere = this.preparation() === null;
    this.api.preparer(this.projetId).subscribe({
      next: (p) => {
        const possibles = p.membres.filter((m) => m.refus === null).map((m) => m.id);
        const gardes = possibles.filter((id) => this.choisis().has(id));
        // À deux seulement, ou aucun, quand ils sont déjà en binôme.
        const complets = p.ensemble && gardes.length < possibles.length ? [] : gardes;
        this.choisis.set(new Set(premiere ? possibles : complets));
        this.lecture.update((n) => n + 1);
        this.preparation.set(p);
      },
      error: (e: unknown) => {
        this.preparation.set(null);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
