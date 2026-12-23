import { DatePipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { EtatVide } from '../commun/etat-vide';
import { minutes } from './creneaux';
import { DisponibilitesApi, JourGrille, MesDisponibilites } from './disponibilites.api';

/** « 08:00:00 » → « 08:00 ». */
export function hhmm(heure: string): string {
  return heure.slice(0, 5);
}

/** Heure de fin d'une case qui commence à « debut » et dure « pas » minutes. */
function finDeCase(debut: string, pas: number): string {
  const m = Math.min(minutes(debut) + pas, 24 * 60 - 1);
  return `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;
}

/**
 * Les cases cochées d'un jour, écrites en plages : « 08:00 – 09:30, 14:00 – 15:00 ». Deux cases
 * qui se suivent forment une seule plage, comme le serveur les enregistre.
 */
export function resumer(cases: string[], cochees: ReadonlySet<string>, pas: number): string {
  const plages: { debut: string; fin: string }[] = [];
  for (const c of cases.filter((x) => cochees.has(x))) {
    const fin = finDeCase(c, pas);
    const derniere = plages.at(-1);
    if (derniere && derniere.fin === hhmm(c)) {
      derniere.fin = fin;
    } else {
      plages.push({ debut: hhmm(c), fin });
    }
  }
  return plages.map((p) => `${p.debut} – ${p.fin}`).join(', ');
}

/**
 * « Mes disponibilités » (US-40) : l'enseignant, le responsable de filière ou l'encadrant externe
 * coche les demi-heures où il peut siéger à un jury, une seule fois pour toutes les filières.
 */
@Component({
  selector: 'app-disponibilites',
  imports: [DatePipe, MatButtonModule, MatIconModule, Chargement, EtatVide],
  templateUrl: './disponibilites.html',
  styleUrls: ['../admin/structure/structure.scss', './disponibilites.scss'],
})
export class Disponibilites implements OnInit {
  private readonly api = inject(DisponibilitesApi);
  private readonly notification = inject(MatSnackBar);

  protected readonly vue = signal<MesDisponibilites | null>(null);
  protected readonly chargement = signal(true);
  protected readonly enregistrement = signal(false);
  protected readonly erreur = signal<string | null>(null);
  /** Cases cochées à l'écran, par date : « 08:00:00 »… */
  protected readonly cochees = signal<ReadonlyMap<string, ReadonlySet<string>>>(new Map());
  /** Vrai dès qu'une case change, jusqu'au prochain enregistrement. */
  protected readonly modifie = signal(false);

  protected readonly nombreCochees = computed(() =>
    [...this.cochees().values()].reduce((total, s) => total + s.size, 0),
  );

  protected readonly hhmm = hhmm;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.lire().subscribe({
      next: (v) => this.afficher(v),
      error: (e: unknown) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  protected estCochee(jour: JourGrille, debut: string): boolean {
    return this.cochees().get(jour.date)?.has(debut) ?? false;
  }

  protected basculer(jour: JourGrille, debut: string): void {
    const actuelles = new Set(this.cochees().get(jour.date));
    if (actuelles.has(debut)) {
      actuelles.delete(debut);
    } else {
      actuelles.add(debut);
    }
    this.remplacer(jour.date, actuelles);
  }

  protected toutCocher(jour: JourGrille): void {
    this.remplacer(jour.date, new Set(jour.cases));
  }

  protected toutDecocher(jour: JourGrille): void {
    this.remplacer(jour.date, new Set());
  }

  protected resume(jour: JourGrille): string {
    const pas = this.vue()?.pasMinutes ?? 30;
    return resumer(jour.cases, this.cochees().get(jour.date) ?? new Set(), pas);
  }

  protected libelleCase(debut: string): string {
    return `${hhmm(debut)} – ${finDeCase(debut, this.vue()?.pasMinutes ?? 30)}`;
  }

  protected enregistrer(): void {
    const cases = [...this.cochees()].flatMap(([date, debuts]) =>
      [...debuts].map((debut) => ({ date, debut: hhmm(debut) })),
    );
    this.enregistrement.set(true);
    this.erreur.set(null);
    this.api.enregistrer(cases).subscribe({
      next: (v) => {
        this.enregistrement.set(false);
        this.afficher(v);
        this.notification.open('Disponibilités enregistrées.', 'Fermer', { duration: 5000 });
      },
      error: (e: unknown) => {
        this.enregistrement.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  private remplacer(date: string, cases: ReadonlySet<string>): void {
    const copie = new Map(this.cochees());
    copie.set(date, cases);
    this.cochees.set(copie);
    this.modifie.set(true);
  }

  private afficher(v: MesDisponibilites): void {
    this.vue.set(v);
    this.cochees.set(new Map(v.jours.map((j) => [j.date, new Set(j.cochees)])));
    this.modifie.set(false);
    this.chargement.set(false);
  }
}
