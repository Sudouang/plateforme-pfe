import { DatePipe } from '@angular/common';
import { LiveAnnouncer } from '@angular/cdk/a11y';
import { Component, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { messageErreurApi } from '../admin/messages';
import { Confirmation } from '../commun/confirmation';
import {
  ApercuConvocations,
  EnvoiConvocations,
  EtatConvocations,
  PlanningApi,
} from './planning.api';

/** Délai entre deux lectures de l'état pendant que les e-mails partent. */
export const INTERVALLE_SUIVI_MS = 2000;

/**
 * Convocations d'un planning publié (US-78, H-27, règle provisoire à confirmer par l'INSTA) : le
 * bouton « Envoyer les convocations » demande confirmation en comptant les destinataires, puis la
 * ligne d'état suit l'envoi. Elle parle de messages « acceptés par le serveur de messagerie », jamais
 * « reçus ». « Reprendre l'envoi » renvoie les échecs et les messages restés à envoyer.
 */
@Component({
  selector: 'app-convocations',
  imports: [DatePipe, MatButtonModule, MatIconModule],
  template: `
    @if (etat(); as e) {
      <div class="convocations" [attr.data-convocations]="planningId()">
        @if (e.envoi; as v) {
          <p class="ligne" role="status" [id]="'convocations-' + planningId()" tabindex="-1">
            <mat-icon aria-hidden="true">{{
              v.enCours
                ? 'schedule_send'
                : v.echecs > 0 || v.interrompu
                  ? 'warning'
                  : 'check_circle'
            }}</mat-icon>
            <span>
              <strong>Convocations</strong> envoyées le
              {{ v.date | date: "d MMMM y 'à' HH:mm" }} par {{ v.auteur }} : {{ resume(v) }}
              @if (v.enCours) {
                Envoi en cours…
              } @else if (v.interrompu) {
                L'envoi a été interrompu (redémarrage du serveur) : reprenez-le.
              }
            </span>
          </p>
          @if (v.nomsNonConvoques.length > 0) {
            <p class="aide">
              @let pluriel = v.nomsNonConvoques.length > 1 ? 's' : '';
              Non convoqué{{ pluriel }}, compte{{ pluriel }} désactivé{{ pluriel }} :
              {{ v.nomsNonConvoques.join(', ') }}. Un compte réactivé reçoit sa convocation avec
              {{ '« Reprendre l’envoi »' }}.
            </p>
          }
          @if (repriseUtile(v)) {
            <button
              mat-stroked-button
              type="button"
              [attr.data-reprendre]="planningId()"
              [disabled]="occupe() || v.enCours"
              [disabledInteractive]="true"
              (click)="reprendre()"
            >
              <mat-icon>forward_to_inbox</mat-icon>
              Reprendre l'envoi
            </button>
          }
        } @else {
          <p class="ligne non-envoyees">
            <mat-icon aria-hidden="true">mail</mat-icon>
            <span
              ><strong>Convocations non envoyées.</strong> Rien ne part tant que vous ne les envoyez
              pas.</span
            >
          </p>
          <button
            mat-flat-button
            type="button"
            [attr.data-convoquer]="planningId()"
            [disabled]="occupe()"
            [disabledInteractive]="true"
            [attr.aria-label]="'Envoyer les convocations de ' + code()"
            (click)="envoyer()"
          >
            <mat-icon>send</mat-icon>
            Envoyer les convocations
          </button>
        }
        @if (erreur(); as message) {
          <p class="erreur" role="alert">{{ message }}</p>
        }
      </div>
    } @else if (erreur(); as message) {
      <p class="erreur" role="alert">{{ message }}</p>
    }
  `,
  styles: `
    .convocations {
      margin: 8px 16px;
    }
    .ligne {
      display: flex;
      gap: 8px;
      align-items: flex-start;
      margin: 0 0 8px;
      &:focus-visible {
        outline: 2px solid var(--pfe-marque);
        outline-offset: 2px;
      }
      mat-icon {
        flex: none;
      }
    }
    .aide {
      margin: 0 0 8px;
      color: var(--pfe-texte-secondaire);
    }
    .erreur {
      color: var(--pfe-danger);
    }
  `,
})
export class Convocations implements OnInit {
  readonly planningId = input.required<number>();
  readonly code = input.required<string>();

  private readonly api = inject(PlanningApi);
  private readonly confirmation = inject(Confirmation);
  private readonly annonceur = inject(LiveAnnouncer);
  private suivi: ReturnType<typeof setTimeout> | null = null;

  protected readonly etat = signal<EtatConvocations | null>(null);
  protected readonly erreur = signal<string | null>(null);
  /** Une demande part : les boutons sont désactivés, un double clic n'envoie rien de plus. */
  protected readonly occupe = signal(false);

  constructor() {
    inject(DestroyRef).onDestroy(() => this.arreterSuivi());
  }

  ngOnInit(): void {
    this.lire();
  }

  protected envoyer(): void {
    const e = this.etat();
    if (!e || this.occupe()) {
      return;
    }
    this.occupe.set(true);
    this.confirmation
      .demander({
        titre: `Envoyer les convocations – ${this.code()}`,
        message: Convocations.destinataires(e.apercu),
        action: 'Envoyer',
      })
      .subscribe((oui) => {
        if (!oui) {
          this.occupe.set(false);
          return;
        }
        this.api.envoyerConvocations(this.planningId(), e.version).subscribe({
          next: (maj) => this.suivre(maj, 'Envoi des convocations lancé.'),
          error: (err: unknown) => this.refuser(err),
        });
      });
  }

  protected reprendre(): void {
    if (this.occupe()) {
      return;
    }
    this.occupe.set(true);
    this.api.reprendreConvocations(this.planningId()).subscribe({
      next: (maj) => this.suivre(maj, 'Reprise de l’envoi des convocations lancée.'),
      error: (err: unknown) => this.refuser(err),
    });
  }

  protected repriseUtile(v: EnvoiConvocations): boolean {
    return v.echecs > 0 || v.aEnvoyer > 0 || v.nonConvoques > 0;
  }

  protected resume(v: EnvoiConvocations): string {
    const parties = [
      `${v.acceptees} message${v.acceptees > 1 ? 's' : ''} accepté${v.acceptees > 1 ? 's' : ''} par le serveur de messagerie`,
    ];
    if (v.echecs > 0) {
      parties.push(`${v.echecs} échec${v.echecs > 1 ? 's' : ''}`);
    }
    if (v.aEnvoyer > 0) {
      parties.push(`${v.aEnvoyer} à envoyer`);
    }
    if (v.nonConvoques > 0) {
      parties.push(`${v.nonConvoques} non convoqué${v.nonConvoques > 1 ? 's' : ''}`);
    }
    return parties.join(', ') + '.';
  }

  /** Le message de confirmation : qui reçoit quoi, et qui ne reçoit rien. */
  static destinataires(a: ApercuConvocations): string {
    const lignes = [
      'Un e-mail et une notification partent vers :',
      `– ${a.jures} membre${a.jures > 1 ? 's' : ''} de jury ;`,
      `– ${a.etudiants} étudiant${a.etudiants > 1 ? 's' : ''} ;`,
    ];
    if (a.externes > 0) {
      lignes.push(
        `– ${a.externes} encadrant${a.externes > 1 ? 's' : ''} externe${a.externes > 1 ? 's' : ''} invité${a.externes > 1 ? 's' : ''} ;`,
      );
    }
    if (a.avis > 0) {
      lignes.push(
        `– ${a.avis} étudiant${a.avis > 1 ? 's' : ''} d'une soutenance non placée, prévenu${a.avis > 1 ? 's' : ''} qu'elle n'est pas encore planifiée.`,
      );
    }
    if (a.nonConvoques.length > 0) {
      lignes.push(`Compte désactivé, non convoqué : ${a.nonConvoques.join(', ')}.`);
    }
    lignes.push(
      'Chaque personne reçoit un seul e-mail. Règle provisoire, à confirmer par l’établissement.',
    );
    return lignes.join('\n');
  }

  private lire(): void {
    this.api.convocations(this.planningId()).subscribe({
      next: (e) => this.suivre(e),
      error: (err: unknown) => this.erreur.set(messageErreurApi(err)),
    });
  }

  /** Affiche l'état ; relit tant que l'envoi tourne, et annonce sa fin. */
  private suivre(e: EtatConvocations, annonce?: string): void {
    const avant = this.etat()?.envoi?.enCours ?? false;
    this.etat.set(e);
    this.occupe.set(false);
    if (annonce) {
      // Une demande acceptée efface le refus précédent ; une simple relecture le laisse visible.
      this.erreur.set(null);
      this.annonceur.announce(annonce);
    }
    this.arreterSuivi();
    if (e.envoi?.enCours) {
      this.suivi = setTimeout(() => this.lire(), INTERVALLE_SUIVI_MS);
    } else if (avant && e.envoi) {
      this.annonceur.announce(`Envoi terminé : ${this.resume(e.envoi)}`);
    }
  }

  private refuser(err: unknown): void {
    this.occupe.set(false);
    this.erreur.set(messageErreurApi(err));
    this.lire();
  }

  private arreterSuivi(): void {
    if (this.suivi !== null) {
      clearTimeout(this.suivi);
      this.suivi = null;
    }
  }
}
