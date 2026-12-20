import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { AuthService } from '../core/auth/auth.service';
import { TableauEncadrant as Vue, TableauEncadrantApi } from './tableau-encadrant.api';
import { BarreProgression } from '../commun/barre-progression';
import { CarteIndicateur, Indicateur } from '../commun/carte-indicateur';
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

/**
 * Les cartes indicateurs de l'encadrant (US-66). Elles ne font que compter ce que l'API fournit :
 * les retards et les dépôts tardifs viennent du serveur, sans recalculer la règle côté client.
 */
export function indicateursEncadrant(v: Vue): Indicateur[] {
  const enRetard = v.projets.filter((p) => p.retards.length > 0).length;
  const tardives = v.aRelire.filter((l) => l.enRetard).length;
  return [
    {
      libelle: 'Projets encadrés',
      valeur: v.projets.length,
      detail: null,
      icone: 'assignment_turned_in',
    },
    {
      libelle: 'Versions à relire',
      valeur: v.aRelire.length,
      detail: tardives > 0 ? `dont ${tardives} déposée${tardives > 1 ? 's' : ''} en retard` : null,
      icone: 'rate_review',
    },
    {
      libelle: 'Projets en retard',
      valeur: enRetard,
      detail:
        enRetard > 0
          ? `sur ${v.projets.length}, au moins un jalon en retard`
          : 'aucun jalon en retard',
      icone: 'warning',
    },
  ];
}

/**
 * Tableau de bord de l'encadrant (US-35), sur sa page d'accueil : les dernières versions qui
 * attendent sa relecture, la plus ancienne d'abord, puis chaque projet suivi avec ses jalons validés,
 * ses retards, sa dernière réunion et ses tâches en retard. Les projets en retard viennent d'abord.
 * Le responsable de filière y arrive aussi (règle de l'US-35), avec un lien vers ses Statistiques.
 * Cartes indicateurs et barres de la charte : US-66.
 */
@Component({
  selector: 'app-tableau-encadrant',
  imports: [
    DatePipe,
    MatButtonModule,
    MatIconModule,
    RouterLink,
    BarreProgression,
    CarteIndicateur,
    Etiquette,
    EnTeteCarte,
    EtatVide,
  ],
  templateUrl: './tableau-encadrant.html',
  styleUrls: [
    '../admin/structure/structure.scss',
    './tableau-etudiant.scss',
    './tableau-encadrant.scss',
  ],
})
export class TableauEncadrantComponent implements OnInit {
  private readonly api = inject(TableauEncadrantApi);
  private readonly auth = inject(AuthService);
  protected readonly utilisateur = this.auth.utilisateur;
  protected readonly estResponsable = this.auth.aLeRole('RESPONSABLE');

  protected readonly vue = signal<Vue | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly depuis = depuis;
  protected readonly avancement = avancement;
  protected readonly indicateurs = indicateursEncadrant;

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
