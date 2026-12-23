import { DatePipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxChange, MatCheckboxModule } from '@angular/material/checkbox';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { messageErreurApi } from '../admin/messages';
import { AuthService } from '../core/auth/auth.service';
import { DonneesReunion, ReunionDialog } from './reunion-dialog';
import { MesReunions, ProjetReunions, ReunionsApi, ReunionVue, TacheVue } from './reunions.api';
import { Etiquette } from '../commun/etiquette';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { Confirmation } from '../commun/confirmation';

/** « 3 tâches à faire, dont 1 en retard » ; null quand tout est fait. */
export function resteAFaire(p: ProjetReunions): string | null {
  const ouvertes = p.reunions.flatMap((r) => r.taches).filter((t) => !t.faite);
  if (ouvertes.length === 0) {
    return null;
  }
  const retard = ouvertes.filter((t) => t.enRetard).length;
  const pluriel = ouvertes.length > 1 ? 's' : '';
  return (
    `${ouvertes.length} tâche${pluriel} à faire` + (retard > 0 ? `, dont ${retard} en retard` : '')
  );
}

/** Vrai si une tâche ouverte du projet est en retard, selon le serveur (fuseau de N'Djamena). */
export function aDesRetards(p: ProjetReunions): boolean {
  return p.reunions.some((r) => r.taches.some((t) => t.enRetard));
}

/**
 * « Réunions » (US-30) : l'encadrant consigne chaque réunion tenue avec le groupe (date, résumé,
 * tâches), la corrige ou la supprime ; le groupe et l'encadrant consultent les comptes rendus et
 * cochent les tâches faites. Les tâches en retard sont signalées. Réunions en cartes et reste à
 * faire en étiquette : US-68.
 */
@Component({
  selector: 'app-reunions',
  imports: [
    DatePipe,
    MatButtonModule,
    MatCheckboxModule,
    MatIconModule,
    Etiquette,
    EnTeteCarte,
    EtatVide,
  ],
  templateUrl: './reunions.html',
  styleUrls: ['../admin/structure/structure.scss', './reunions.scss'],
})
export class Reunions implements OnInit {
  private readonly api = inject(ReunionsApi);
  private readonly auth = inject(AuthService);
  private readonly notification = inject(MatSnackBar);
  private readonly dialogue = inject(MatDialog);
  private readonly confirmation = inject(Confirmation);

  protected readonly suivi = signal<MesReunions | null>(null);
  protected readonly erreur = signal<string | null>(null);
  /** Tâches dont le nouvel état part au serveur. */
  protected readonly envois = signal<ReadonlySet<number>>(new Set());
  protected readonly etudiant = computed(() => this.auth.utilisateur()?.role === 'ETUDIANT');
  protected readonly resteAFaire = resteAFaire;
  protected readonly aDesRetards = aDesRetards;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.mesReunions().subscribe({
      next: (s) => this.suivi.set(s),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  /** Ouvre la saisie d'une nouvelle réunion, ou la correction d'une réunion existante. */
  protected saisir(p: ProjetReunions, reunion?: ReunionVue): void {
    const s = this.suivi();
    if (!s) {
      return;
    }
    this.dialogue
      .open<ReunionDialog, DonneesReunion, ReunionVue>(ReunionDialog, {
        width: '680px',
        maxWidth: '95vw',
        data: {
          projetId: p.id,
          projet: p.titre,
          debutAnnee: s.debutAnnee,
          finAnnee: s.finAnnee,
          reunion,
        },
      })
      .afterClosed()
      .subscribe((r) => {
        if (!r) {
          return;
        }
        this.remplacer(p, (liste) => trier([r, ...liste.filter((x) => x.id !== r.id)]));
        this.notification.open(
          reunion
            ? 'Compte rendu corrigé.'
            : 'Réunion consignée. Le groupe est prévenu par e-mail.',
          'OK',
          { duration: 6000 },
        );
      });
  }

  protected supprimer(p: ProjetReunions, r: ReunionVue, date: string): void {
    const n = r.taches.length;
    const taches = n === 0 ? '' : ` et ${n === 1 ? 'sa tâche' : `ses ${n} tâches`}`;
    this.confirmation
      .demander({
        titre: 'Supprimer le compte rendu',
        message: `Supprimer le compte rendu de la réunion du ${date}${taches} ?`,
        action: 'Supprimer',
        danger: true,
      })
      .subscribe((oui) => {
        if (oui) {
          this.effacer(p, r);
        }
      });
  }

  private effacer(p: ProjetReunions, r: ReunionVue): void {
    this.api.supprimer(r.id).subscribe({
      next: () => {
        this.remplacer(p, (liste) => liste.filter((x) => x.id !== r.id));
        this.notification.open('Compte rendu supprimé.', 'OK', { duration: 6000 });
      },
      error: (e: unknown) =>
        this.notification.open(messageErreurApi(e), 'Fermer', { duration: 8000 }),
    });
  }

  /** Coche ou décoche une tâche ; en cas d'échec, la case reprend son état. */
  protected marquer(p: ProjetReunions, t: TacheVue, evenement: MatCheckboxChange): void {
    this.basculerEnvoi(t.id, true);
    this.api.marquer(t.id, evenement.checked).subscribe({
      next: (maj) => {
        this.basculerEnvoi(t.id, false);
        this.remplacer(p, (liste) =>
          liste.map((r) => ({ ...r, taches: r.taches.map((x) => (x.id === maj.id ? maj : x)) })),
        );
      },
      error: (e: unknown) => {
        this.basculerEnvoi(t.id, false);
        evenement.source.checked = t.faite;
        this.notification.open(messageErreurApi(e), 'Fermer', { duration: 8000 });
      },
    });
  }

  private basculerEnvoi(id: number, enCours: boolean): void {
    this.envois.update((s) => {
      const suite = new Set(s);
      if (enCours) {
        suite.add(id);
      } else {
        suite.delete(id);
      }
      return suite;
    });
  }

  /** Met à jour les réunions d'un projet dans la page. */
  private remplacer(p: ProjetReunions, changer: (reunions: ReunionVue[]) => ReunionVue[]): void {
    this.suivi.update((s) =>
      s
        ? {
            ...s,
            projets: s.projets.map((x) =>
              x.id === p.id ? { ...x, reunions: changer(x.reunions) } : x,
            ),
          }
        : s,
    );
  }
}

/** La plus récente d'abord, comme le serveur ; à date égale, la dernière créée d'abord. */
function trier(reunions: ReunionVue[]): ReunionVue[] {
  return [...reunions].sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id);
}
