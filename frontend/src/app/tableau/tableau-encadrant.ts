import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { AuthService } from '../core/auth/auth.service';
import { TableauEncadrant as Vue, TableauEncadrantApi } from './tableau-encadrant.api';
import { Etiquette } from '../commun/etiquette';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';

/** « déposé aujourd'hui », « déposé hier », « déposé il y a 3 jours ». */
export function depuis(jours: number): string {
  if (jours <= 0) {
    return "déposé aujourd'hui";
  }
  return jours === 1 ? 'déposé hier' : `déposé il y a ${jours} jours`;
}

/** « 2 jalons validés sur 5 ». */
export function avancement(valides: number, jalons: number): string {
  return `${valides} jalon${valides > 1 ? 's' : ''} validé${valides > 1 ? 's' : ''} sur ${jalons}`;
}

/** Part des jalons validés, en pourcentage entier. */
export function pourcentage(valides: number, jalons: number): number {
  return jalons === 0 ? 0 : Math.round((valides * 100) / jalons);
}

/**
 * Tableau de bord de l'encadrant (US-35), sur sa page d'accueil : les dernières versions qui
 * attendent sa relecture, la plus ancienne d'abord, puis chaque projet suivi avec ses jalons validés,
 * ses retards, sa dernière réunion et ses tâches en retard. Les projets en retard viennent d'abord.
 */
@Component({
  selector: 'app-tableau-encadrant',
  imports: [DatePipe, MatButtonModule, MatIconModule, RouterLink, Etiquette, EnTeteCarte, EtatVide],
  templateUrl: './tableau-encadrant.html',
  styleUrls: [
    '../admin/structure/structure.scss',
    './tableau-etudiant.scss',
    './tableau-encadrant.scss',
  ],
})
export class TableauEncadrantComponent implements OnInit {
  private readonly api = inject(TableauEncadrantApi);
  protected readonly utilisateur = inject(AuthService).utilisateur;

  protected readonly vue = signal<Vue | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly depuis = depuis;
  protected readonly avancement = avancement;
  protected readonly pourcentage = pourcentage;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.tableau().subscribe({
      next: (v) => this.vue.set(v),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }
}
