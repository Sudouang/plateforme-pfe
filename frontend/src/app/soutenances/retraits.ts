import { DatePipe } from '@angular/common';
import { LiveAnnouncer } from '@angular/cdk/a11y';
import { Component, DestroyRef, effect, inject, input, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { messageErreurApi } from '../admin/messages';
import { INTERVALLE_SUIVI_MS } from './convocations';
import { AvisRetrait, PlanningApi, Retraits as RetraitsVue, RetraitVue } from './planning.api';

/**
 * Historique des publications retirées d'une filière pour l'année active (US-79, H-28, règle
 * provisoire à confirmer par l'INSTA). Il reste visible après une nouvelle génération. Chaque retrait
 * dit qui avait publié et quand, qui a retiré et pourquoi (motif interne, lu seulement du responsable
 * de la filière et de l'administration), puis l'état de l'avis envoyé aux personnes convoquées :
 * des messages « acceptés par le serveur de messagerie », jamais « reçus ». « Reprendre l'envoi de
 * l'avis » renvoie les échecs, tant que le planning n'a pas été publié à nouveau.
 *
 * {@link cle} change avec la version du planning : l'historique est relu après un retrait ou une
 * nouvelle publication.
 */
@Component({
  selector: 'app-retraits',
  imports: [DatePipe, MatButtonModule, MatIconModule],
  template: `
    @if (vue(); as v) {
      @if (v.retraits.length > 0) {
        <div class="retraits" [attr.data-retraits]="filiereId()">
          <h3 class="titre">
            Publication{{ v.retraits.length > 1 ? 's' : '' }} retirée{{
              v.retraits.length > 1 ? 's' : ''
            }}
          </h3>
          <ul>
            @for (r of v.retraits; track r.id) {
              <li [attr.data-retrait]="r.id">
                <p>
                  Publié le {{ r.publieLe | date: "d MMMM y 'à' HH:mm" }} par {{ r.publiePar }},
                  retiré le {{ r.retireLe | date: "d MMMM y 'à' HH:mm" }} par {{ r.retirePar }}.
                </p>
                <p class="motif"><strong>Motif (interne) :</strong> {{ r.motif }}</p>
                @if (r.avis; as a) {
                  <p class="ligne" role="status">
                    <mat-icon aria-hidden="true">{{
                      a.enCours
                        ? 'schedule_send'
                        : a.echecs > 0 || a.interrompu
                          ? 'warning'
                          : 'check_circle'
                    }}</mat-icon>
                    <span>
                      <strong>Avis de retrait :</strong> {{ resume(a) }}
                      @if (a.enCours) {
                        Envoi en cours…
                      } @else if (a.interrompu) {
                        L'envoi a été interrompu (redémarrage du serveur).
                      }
                    </span>
                  </p>
                  @if (a.nomsNonPrevenus.length > 0) {
                    <p class="aide">
                      @let pluriel = a.nomsNonPrevenus.length > 1 ? 's' : '';
                      Non prévenu{{ pluriel }}, compte{{ pluriel }} désactivé{{ pluriel }} :
                      {{ a.nomsNonPrevenus.join(', ') }}.
                    </p>
                  }
                  @if (a.reprisePossible) {
                    <button
                      mat-stroked-button
                      type="button"
                      [attr.data-reprendre-avis]="r.id"
                      [disabled]="occupe()"
                      [disabledInteractive]="true"
                      (click)="reprendre(r)"
                    >
                      <mat-icon>forward_to_inbox</mat-icon>
                      Reprendre l'envoi de l'avis
                    </button>
                  } @else if (a.sansReprise && aReprendre(a)) {
                    <p class="aide">{{ a.sansReprise }}</p>
                  }
                } @else {
                  <p class="aide">
                    Aucune convocation n'avait été envoyée : personne n'a été prévenu.
                  </p>
                }
              </li>
            }
          </ul>
          @if (erreur(); as message) {
            <p class="erreur" role="alert">{{ message }}</p>
          }
        </div>
      }
    } @else if (erreur(); as message) {
      <p class="erreur" role="alert">{{ message }}</p>
    }
  `,
  styles: `
    .retraits {
      margin: 8px 16px;
    }
    .titre {
      margin: 8px 0 4px;
      font-size: 15px;
    }
    ul {
      margin: 0;
      padding: 0;
      list-style: none;
    }
    li {
      padding: 8px 0;
      border-top: 1px solid var(--pfe-neutre-fond);
      p {
        margin: 0 0 6px;
      }
    }
    .motif {
      overflow-wrap: anywhere;
    }
    .ligne {
      display: flex;
      gap: 8px;
      align-items: flex-start;
      mat-icon {
        flex: none;
      }
    }
    .aide {
      color: var(--pfe-texte-secondaire);
    }
    .erreur {
      color: var(--pfe-danger);
    }
  `,
})
export class Retraits {
  readonly filiereId = input.required<number>();
  readonly cle = input<number | null>(null);

  private readonly api = inject(PlanningApi);
  private readonly annonceur = inject(LiveAnnouncer);
  private suivi: ReturnType<typeof setTimeout> | null = null;

  protected readonly vue = signal<RetraitsVue | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly occupe = signal(false);

  constructor() {
    inject(DestroyRef).onDestroy(() => this.arreterSuivi());
    effect(() => {
      this.filiereId();
      this.cle();
      untracked(() => this.lire());
    });
  }

  protected reprendre(r: RetraitVue): void {
    if (this.occupe()) {
      return;
    }
    this.occupe.set(true);
    this.api.reprendreAvis(r.id).subscribe({
      next: (v) => {
        this.erreur.set(null);
        this.annonceur.announce('Reprise de l’envoi de l’avis de retrait lancée.');
        this.suivre(v);
      },
      error: (e: unknown) => {
        this.occupe.set(false);
        this.erreur.set(messageErreurApi(e));
        this.lire();
      },
    });
  }

  /** Des messages restent à renvoyer : échecs ou envoi interrompu. */
  protected aReprendre(a: AvisRetrait): boolean {
    return a.echecs > 0 || a.aEnvoyer > 0;
  }

  protected resume(a: AvisRetrait): string {
    const parties = [
      `${a.acceptees} message${a.acceptees > 1 ? 's' : ''} accepté${a.acceptees > 1 ? 's' : ''} par le serveur de messagerie`,
    ];
    if (a.echecs > 0) {
      parties.push(`${a.echecs} échec${a.echecs > 1 ? 's' : ''}`);
    }
    if (a.aEnvoyer > 0) {
      parties.push(`${a.aEnvoyer} à envoyer`);
    }
    if (a.nonPrevenus > 0) {
      parties.push(`${a.nonPrevenus} non prévenu${a.nonPrevenus > 1 ? 's' : ''}`);
    }
    return parties.join(', ') + '.';
  }

  private lire(): void {
    this.api.retraits(this.filiereId()).subscribe({
      next: (v) => this.suivre(v),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  /** Affiche l'historique ; relit tant qu'un avis part, et annonce la fin de l'envoi. */
  private suivre(v: RetraitsVue): void {
    const avant = this.vue()?.retraits.find((r) => r.avis?.enCours)?.id;
    this.vue.set(v);
    this.occupe.set(false);
    this.arreterSuivi();
    const enCours = v.retraits.find((r) => r.avis?.enCours);
    if (enCours) {
      this.suivi = setTimeout(() => this.lire(), INTERVALLE_SUIVI_MS);
    } else {
      const fini = v.retraits.find((r) => r.id === avant)?.avis;
      if (fini) {
        this.annonceur.announce(`Envoi de l’avis de retrait terminé : ${this.resume(fini)}`);
      }
    }
  }

  private arreterSuivi(): void {
    if (this.suivi !== null) {
      clearTimeout(this.suivi);
      this.suivi = null;
    }
  }
}
