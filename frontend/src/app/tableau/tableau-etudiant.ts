import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { AuthService } from '../core/auth/auth.service';
import {
  Echeance,
  Etapes,
  TableauEtudiant as Vue,
  TableauEtudiantApi,
} from './tableau-etudiant.api';
import { CarteIndicateur, Indicateur } from '../commun/carte-indicateur';
import { Etiquette, EtatEtiquette } from '../commun/etiquette';
import { DejaSoutenu } from '../commun/deja-soutenu';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';

/** « dans 5 jours », « demain », « aujourd'hui », « il y a 2 jours ». */
export function quand(jours: number): string {
  if (jours === 0) {
    return "aujourd'hui";
  }
  if (jours === 1) {
    return 'demain';
  }
  if (jours > 1) {
    return `dans ${jours} jours`;
  }
  return jours === -1 ? 'hier' : `il y a ${-jours} jours`;
}

/**
 * Les cartes indicateurs de l'étudiant (US-66). Le nombre de jours et les retards viennent de
 * l'API, qui les calcule en jours calendaires à l'heure de N'Djamena : rien n'est recalculé ici.
 */
export function indicateursEtudiant(v: Vue): Indicateur[] {
  const p = v.prochaine;
  const r = v.reunion;
  const aFaire = r?.aFaire.length ?? 0;
  return [
    {
      libelle: 'Prochaine échéance',
      valeur: p ? majuscule(quand(p.jours)) : '—',
      detail: p ? p.nom : 'Aucun jalon à venir',
      icone: 'flag',
    },
    {
      libelle: 'Jalons en retard',
      valeur: v.retards.length,
      detail: v.retards.length > 0 ? v.retards.map((e) => e.nom).join(', ') : 'Aucun retard',
      icone: 'warning',
    },
    {
      libelle: 'Tâches à faire',
      valeur: aFaire,
      detail: r
        ? `sur ${r.taches} ${r.taches > 1 ? 'tâches' : 'tâche'} de la dernière réunion`
        : 'Aucune réunion consignée',
      icone: 'fact_check',
    },
  ];
}

function majuscule(texte: string): string {
  return texte.charAt(0).toUpperCase() + texte.slice(1);
}

/** État de l'étiquette (US-64) qui accompagne ce libellé. */
export function etatEcheance(e: Echeance): EtatEtiquette {
  return ETATS_ECHEANCE[e.etat];
}

const ETATS_ECHEANCE: Record<Echeance['etat'], EtatEtiquette> = {
  AUCUN: 'neutre',
  EN_ATTENTE: 'info',
  A_REVOIR: 'attention',
  VALIDE: 'succes',
};

/** Ce qu'il reste à faire pour un jalon, d'après la dernière version déposée. */
export function libelleEtat(e: Echeance): string {
  switch (e.etat) {
    case 'VALIDE':
      return `Validé (v${e.version})`;
    case 'A_REVOIR':
      return `À revoir (v${e.version}) : déposez une version corrigée`;
    case 'EN_ATTENTE':
      return `Déposé (v${e.version}), en attente de relecture`;
    default:
      return 'Rien déposé';
  }
}

/** Phrase sur le binôme avant l'affectation. */
export function etatBinome(e: Etapes): string {
  if (!e.binomesAutorises) {
    return 'Votre filière réalise le PFE seul cette année.';
  }
  if (e.binomeComplet) {
    return `Vous formez un binôme avec ${e.camarade}.`;
  }
  if (e.invitationEnvoyee) {
    return `Invitation envoyée à ${e.invitationEnvoyee}, en attente de sa réponse.`;
  }
  if (e.invitationsRecues > 0) {
    return e.invitationsRecues > 1
      ? `Vous avez reçu ${e.invitationsRecues} invitations à former un binôme.`
      : 'Vous avez reçu une invitation à former un binôme.';
  }
  return 'Vous êtes seul pour le moment.';
}

/** Phrase sur les vœux avant l'affectation. */
export function etatVoeux(e: Etapes): string {
  const n =
    e.voeux === 0
      ? 'Aucun vœu classé'
      : `${e.voeux} vœu${e.voeux > 1 ? 'x' : ''} classé${e.voeux > 1 ? 's' : ''}`;
  if (!e.dateLimiteVoeux) {
    return `${n}. La date limite n'est pas encore fixée.`;
  }
  return e.voeuxOuverts ? `${n}. Modifiables jusqu'au` : `${n}. Campagne close depuis le`;
}

/**
 * Tableau de bord de l'étudiant (US-34), sur sa page d'accueil. Avant l'affectation : son binôme et
 * ses vœux. Ensuite : son sujet, le prochain jalon et l'état de son livrable, les jalons en retard,
 * les trois dernières relectures de l'encadrant et la dernière réunion avec ses tâches à faire.
 * Cartes indicateurs de la charte : US-66. Un résultat publié est signalé sans la note (US-53).
 */
@Component({
  selector: 'app-tableau-etudiant',
  imports: [
    DatePipe,
    MatButtonModule,
    MatIconModule,
    RouterLink,
    CarteIndicateur,
    Etiquette,
    DejaSoutenu,
    EnTeteCarte,
    EtatVide,
  ],
  templateUrl: './tableau-etudiant.html',
  styleUrls: ['../admin/structure/structure.scss', './tableau-etudiant.scss'],
})
export class TableauEtudiantComponent implements OnInit {
  private readonly api = inject(TableauEtudiantApi);
  protected readonly utilisateur = inject(AuthService).utilisateur;

  protected readonly vue = signal<Vue | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly quand = quand;
  protected readonly libelleEtat = libelleEtat;
  protected readonly etatEcheance = etatEcheance;
  protected readonly etatBinome = etatBinome;
  protected readonly etatVoeux = etatVoeux;
  protected readonly indicateurs = indicateursEtudiant;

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
