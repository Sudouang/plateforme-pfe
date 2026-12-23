import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { Confirmation } from '../commun/confirmation';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { hhmm } from './disponibilites';
import { PlanningApi, PlanningFiliere, Plannings, ROLES_JURY } from './planning.api';

/**
 * « Planning des soutenances » (US-41) : le responsable de filière, ou l'administrateur, génère le
 * planning de chaque filière avec l'algorithme glouton. Le résultat est un brouillon, publié au
 * sprint 7 ; les soutenances non placées sont listées avec la contrainte qui bloque.
 */
@Component({
  selector: 'app-planning',
  imports: [DatePipe, MatButtonModule, MatIconModule, RouterLink, Chargement, EnTeteCarte, EtatVide],
  templateUrl: './planning.html',
  styleUrls: ['../admin/structure/structure.scss', './planning.scss'],
})
export class Planning implements OnInit {
  private readonly api = inject(PlanningApi);
  private readonly confirmation = inject(Confirmation);
  private readonly notification = inject(MatSnackBar);

  protected readonly vue = signal<Plannings | null>(null);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);
  /** Filière dont le planning est en cours de calcul. */
  protected readonly enCours = signal<number | null>(null);
  /** Refus du serveur, par filière. */
  protected readonly refus = signal<Record<number, string>>({});
  protected readonly roles = ROLES_JURY;
  protected readonly hhmm = hhmm;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.lister().subscribe({
      next: (v) => {
        this.vue.set(v);
        this.chargement.set(false);
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  /** Ce qui manque pour générer, en toutes lettres ; null si tout est prêt. */
  protected manque(f: PlanningFiliere): string | null {
    if (f.creneaux === 0) {
      return "Définissez d'abord la période des soutenances : cette filière n'a encore aucun créneau.";
    }
    if (f.projets === 0) {
      return "Cette filière n'a aucun projet à soutenir cette année.";
    }
    if (this.vue()?.sallesActives === 0) {
      return "Aucune salle n'est active : l'administrateur doit en ajouter ou en réactiver une.";
    }
    return null;
  }

  protected generer(f: PlanningFiliere): void {
    if (!f.planning) {
      this.lancer(f, false);
      return;
    }
    const n = f.planning.soutenances.length;
    this.confirmation
      .demander({
        titre: 'Générer à nouveau',
        message:
          `Le planning brouillon actuel de ${f.code} (${n} soutenance${n > 1 ? 's' : ''} placée` +
          `${n > 1 ? 's' : ''}) sera remplacé par un nouveau calcul. Continuer ?`,
        action: 'Générer à nouveau',
      })
      .subscribe((oui) => {
        if (oui) {
          this.lancer(f, true);
        }
      });
  }

  private lancer(f: PlanningFiliere, remplacer: boolean): void {
    this.enCours.set(f.filiereId);
    this.refus.update(({ [f.filiereId]: _, ...autres }) => autres);
    this.api.generer(f.filiereId, remplacer).subscribe({
      next: (maj) => {
        this.enCours.set(null);
        const p = maj.planning!;
        this.notification.open(
          `Planning de ${maj.code} généré : ${p.soutenances.length} soutenance(s) placée(s), ` +
            `${p.nonPlacees.length} non placée(s).`,
          'Fermer',
          { duration: 6000 },
        );
        this.vue.update((v) =>
          v
            ? { ...v, filieres: v.filieres.map((x) => (x.filiereId === maj.filiereId ? maj : x)) }
            : v,
        );
      },
      error: (e: unknown) => {
        this.enCours.set(null);
        this.refus.update((r) => ({ ...r, [f.filiereId]: messageErreurApi(e) }));
      },
    });
  }
}
