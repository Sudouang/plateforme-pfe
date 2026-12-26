import {
  CdkDrag,
  CdkDragDrop,
  CdkDragStart,
  CdkDropList,
  CdkDropListGroup,
} from '@angular/cdk/drag-drop';
import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, output, signal } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { hhmm } from './disponibilites';
import { PlaceSalle, PlanningApi, PlanningVue, SoutenanceVue } from './planning.api';
import { NouvellePlace } from './deplacer-dialog';

/** Une case de la grille : un créneau et une salle. */
export interface CaseGrille {
  creneauId: number;
  salleId: number;
}

/** Demande de déplacement émise au dépôt d'une soutenance sur une autre case. */
export interface DepotSoutenance extends NouvellePlace {
  soutenance: SoutenanceVue;
}

/** Créneaux d'une même journée. */
interface Journee {
  date: string;
  creneaux: PlanningVue['creneaux'];
}

/**
 * Grille créneaux × salles d'un planning brouillon (US-44), affichée à partir de 960 px : on y
 * déplace une soutenance par glisser-déposer. Au début du glissement, le serveur donne l'état de
 * chaque case ; tant que sa réponse n'est pas arrivée, le dépôt reste possible et le serveur tranche.
 * Chaque état est donné par une icône et un texte, pas par la couleur seule. Le dialogue
 * « Déplacer » de la liste reste l'équivalent au clavier.
 */
@Component({
  selector: 'app-grille-planning',
  imports: [CdkDrag, CdkDropList, CdkDropListGroup, DatePipe, MatIconModule],
  templateUrl: './grille-planning.html',
  styleUrl: './grille-planning.scss',
})
export class GrillePlanning {
  private readonly api = inject(PlanningApi);

  readonly planning = input.required<PlanningVue>();
  readonly code = input.required<string>();
  /** Un déplacement est en cours d'envoi : plus de glissement jusqu'à la réponse. */
  readonly occupe = input(false);
  readonly deposer = output<DepotSoutenance>();

  protected readonly hhmm = hhmm;
  /** Soutenance en cours de glissement. */
  protected readonly glissee = signal<SoutenanceVue | null>(null);
  /** État des cases pour la soutenance glissée, par clé « créneau-salle » ; vide tant qu'il n'est pas arrivé. */
  protected readonly etats = signal<ReadonlyMap<string, PlaceSalle>>(new Map());
  /** Case survolée pendant le glissement. */
  protected readonly survol = signal<CaseGrille | null>(null);

  protected readonly journees = computed<Journee[]>(() => {
    const parDate = new Map<string, PlanningVue['creneaux']>();
    for (const c of this.planning().creneaux) {
      parDate.set(c.date, [...(parDate.get(c.date) ?? []), c]);
    }
    return [...parDate].map(([date, creneaux]) => ({ date, creneaux }));
  });

  /** Soutenances par case. */
  private readonly occupation = computed(() => {
    const m = new Map<string, SoutenanceVue>();
    for (const s of this.planning().soutenances) {
      m.set(this.cle(s.creneauId, s.salleId), s);
    }
    return m;
  });

  /** Texte de l'état de la case survolée, affiché sous la grille. */
  protected readonly etatSurvol = computed(() => {
    const c = this.survol();
    const s = this.glissee();
    if (!c || !s) {
      return null;
    }
    const etat = this.etats().get(this.cle(c.creneauId, c.salleId));
    if (!etat) {
      return 'Vérification de cette place…';
    }
    if (etat.actuelle) {
      return 'Place actuelle : la reposer ici ne change rien.';
    }
    return etat.possible ? `Place possible : ${etat.nom}.` : `Refusée : ${etat.raison}`;
  });

  protected cle(creneauId: number, salleId: number): string {
    return `${creneauId}-${salleId}`;
  }

  protected soutenance(creneauId: number, salleId: number): SoutenanceVue | undefined {
    return this.occupation().get(this.cle(creneauId, salleId));
  }

  /** État connu d'une case pendant le glissement : 'possible', 'refusee', ou null si inconnu. */
  protected etat(creneauId: number, salleId: number): 'possible' | 'refusee' | null {
    const e = this.etats().get(this.cle(creneauId, salleId));
    if (!this.glissee() || !e || e.actuelle) {
      return null;
    }
    return e.possible ? 'possible' : 'refusee';
  }

  protected commencer(event: CdkDragStart<SoutenanceVue>): void {
    const s = event.source.data;
    this.glissee.set(s);
    this.etats.set(new Map());
    this.api.places(this.planning().id, s.id).subscribe({
      next: (p) => {
        if (this.glissee()?.id !== s.id) {
          return;
        }
        const m = new Map<string, PlaceSalle>();
        for (const c of p.creneaux) {
          for (const sa of c.salles) {
            m.set(this.cle(c.creneauId, sa.salleId), sa);
          }
        }
        this.etats.set(m);
      },
      // Sans réponse, le dépôt reste possible : le serveur tranchera.
      error: () => this.etats.set(new Map()),
    });
  }

  protected entrer(c: CaseGrille): void {
    this.survol.set(c);
  }

  protected deposerSur(event: CdkDragDrop<CaseGrille, CaseGrille, SoutenanceVue>): void {
    const s = event.item.data;
    const cible = event.container.data;
    this.glissee.set(null);
    this.survol.set(null);
    this.etats.set(new Map());
    // Reposée sur sa place : rien à faire, ni trace ni nouvelle version.
    if (cible.creneauId === s.creneauId && cible.salleId === s.salleId) {
      return;
    }
    this.deposer.emit({ soutenance: s, creneauId: cible.creneauId, salleId: cible.salleId });
  }

  protected terminer(): void {
    this.glissee.set(null);
    this.survol.set(null);
  }
}
