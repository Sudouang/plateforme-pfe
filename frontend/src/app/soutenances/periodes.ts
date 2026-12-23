import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { DonneesPeriodeDialog, PeriodeDialog } from './periode-dialog';
import { Creneau, JOURS, PeriodeFiliere, Periodes as Vue, PeriodesApi } from './periodes.api';

/** Créneaux d'un jour, pour le tableau récapitulatif. */
export interface JourneeCreneaux {
  date: string;
  creneaux: Creneau[];
}

/** Regroupe des créneaux triés par jour. */
export function parJour(creneaux: Creneau[]): JourneeCreneaux[] {
  const journees: JourneeCreneaux[] = [];
  for (const c of creneaux) {
    const derniere = journees.at(-1);
    if (derniere?.date === c.date) {
      derniere.creneaux.push(c);
    } else {
      journees.push({ date: c.date, creneaux: [c] });
    }
  }
  return journees;
}

/**
 * « Période des soutenances » (US-39) : le responsable de filière, ou l'administrateur, fixe pour
 * chacune de ses filières la période, les horaires et la durée, et les créneaux sont générés.
 */
@Component({
  selector: 'app-periodes',
  imports: [DatePipe, MatButtonModule, MatIconModule, Chargement, EnTeteCarte, EtatVide],
  templateUrl: './periodes.html',
  styleUrls: ['../admin/structure/structure.scss', './periodes.scss'],
})
export class Periodes implements OnInit {
  private readonly api = inject(PeriodesApi);
  private readonly dialogue = inject(MatDialog);
  private readonly notification = inject(MatSnackBar);

  protected readonly vue = signal<Vue | null>(null);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);
  protected readonly parJour = parJour;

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

  protected definir(f: PeriodeFiliere): void {
    const v = this.vue();
    if (!v) {
      return;
    }
    const data: DonneesPeriodeDialog = {
      filiere: f,
      defauts: v.defauts,
      annee: v.annee,
      debutAnnee: v.debutAnnee,
      finAnnee: v.finAnnee,
    };
    this.dialogue
      .open(PeriodeDialog, { data, maxWidth: '680px', width: '95vw' })
      .afterClosed()
      .subscribe((maj: PeriodeFiliere | undefined) => {
        if (maj) {
          this.notification.open(
            `${maj.creneaux.length} créneaux générés pour ${maj.code}.`,
            'Fermer',
            { duration: 5000 },
          );
          this.vue.update((ancienne) =>
            ancienne
              ? {
                  ...ancienne,
                  filieres: ancienne.filieres.map((x) => (x.filiereId === maj.filiereId ? maj : x)),
                }
              : ancienne,
          );
        }
      });
  }

  /** « lundi à vendredi » si les jours se suivent, sinon leur liste. */
  protected jours(f: PeriodeFiliere): string {
    const js = f.periode?.jours ?? [];
    const index = js.map((j) => JOURS.findIndex((x) => x.valeur === j));
    const libelle = (i: number) => JOURS[i].libelle.toLowerCase();
    const suivis = index.every((i, k) => k === 0 || i === index[k - 1] + 1);
    if (js.length > 2 && suivis) {
      return `${libelle(index[0])} à ${libelle(index[index.length - 1])}`;
    }
    return index.map(libelle).join(', ');
  }

  protected hhmm(h: string | null | undefined): string {
    return h ? h.slice(0, 5) : '';
  }
}
