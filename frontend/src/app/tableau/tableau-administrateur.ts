import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { AuthService, LIBELLES_ROLES } from '../core/auth/auth.service';
import {
  Activite,
  TableauAdministrateur as Vue,
  TableauAdministrateurApi,
} from './tableau-administrateur.api';
import { Etiquette } from '../commun/etiquette';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';

/** Les chiffres de l'activité récente, dans l'ordre d'affichage. */
export function chiffresActivite(a: Activite): { libelle: string; valeur: number }[] {
  return [
    { libelle: 'Sujets soumis', valeur: a.sujetsSoumis },
    { libelle: 'Livrables déposés', valeur: a.livrablesDeposes },
    { libelle: 'Relectures', valeur: a.relectures },
    { libelle: 'Réunions saisies', valeur: a.reunions },
    { libelle: 'Nouveaux comptes', valeur: a.nouveauxComptes },
  ];
}

/**
 * Tableau de bord d'utilisation de l'administrateur (US-37), sur sa page d'accueil : les comptes
 * actifs par rôle avec leurs connexions récentes, les étudiants par filière et les enseignants par
 * département, puis l'activité des derniers jours.
 */
@Component({
  selector: 'app-tableau-administrateur',
  imports: [MatButtonModule, RouterLink, Etiquette, EnTeteCarte, EtatVide],
  templateUrl: './tableau-administrateur.html',
  styleUrls: [
    '../admin/structure/structure.scss',
    './tableau-etudiant.scss',
    './tableau-administrateur.scss',
  ],
})
export class TableauAdministrateurComponent implements OnInit {
  private readonly api = inject(TableauAdministrateurApi);
  protected readonly utilisateur = inject(AuthService).utilisateur;

  protected readonly vue = signal<Vue | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly libellesRoles = LIBELLES_ROLES;
  protected readonly chiffresActivite = chiffresActivite;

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
