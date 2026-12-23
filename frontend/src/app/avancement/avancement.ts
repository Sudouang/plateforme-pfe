import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { Avancement as Vue, AvancementApi, EtatJalon, ProjetAvancement } from './avancement.api';
import { BarreProgression } from '../commun/barre-progression';
import { Etiquette } from '../commun/etiquette';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';

/** Libellé d'une case du tableau : l'état de la dernière version, ou ce qui manque. */
export function libelleEtat(e: EtatJalon): string {
  switch (e.etat) {
    case 'VALIDE':
      return `Validé (v${e.version})`;
    case 'A_REVOIR':
      return `À revoir (v${e.version})`;
    case 'EN_ATTENTE':
      return `En attente de relecture (v${e.version})`;
    default:
      return e.enRetard ? 'Rien déposé' : 'À venir';
  }
}

/** « 2 projets en retard », « 1 jalon en retard »… */
export function compte(n: number, mot: string): string {
  return `${n} ${mot}${n > 1 ? 's' : ''}`;
}

/**
 * « Avancement » (US-31) : pour chaque filière du responsable (toutes pour l'administrateur), la
 * part des projets dont le livrable de chaque jalon est validé, puis les projets, en retard
 * d'abord. Un projet est en retard sur un jalon dont la date limite est passée sans version
 * validée : la case est en rouge, avec une icône et le mot « En retard ». Barres et retards en
 * composants de la charte (US-68).
 */
@Component({
  selector: 'app-avancement',
  imports: [
    DatePipe,
    MatButtonModule,
    MatCheckboxModule,
    MatIconModule,
    RouterLink,
    BarreProgression,
    Etiquette,
    EnTeteCarte,
    EtatVide,
  ],
  templateUrl: './avancement.html',
  styleUrls: ['../admin/structure/structure.scss', './avancement.scss'],
})
export class Avancement implements OnInit {
  private readonly api = inject(AvancementApi);

  protected readonly vue = signal<Vue | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly retardsSeulement = signal(false);
  protected readonly libelle = libelleEtat;
  protected readonly compte = compte;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.avancement().subscribe({
      next: (v) => this.vue.set(v),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected visibles(projets: ProjetAvancement[]): ProjetAvancement[] {
    return this.retardsSeulement() ? projets.filter((p) => p.retards > 0) : projets;
  }

  protected classe(e: EtatJalon): string {
    const base = { AUCUN: 'aucun', EN_ATTENTE: 'attente', A_REVOIR: 'revoir', VALIDE: 'valide' }[
      e.etat
    ];
    return e.enRetard ? `${base} retard` : base;
  }
}
