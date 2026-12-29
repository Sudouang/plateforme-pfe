import { LiveAnnouncer } from '@angular/cdk/a11y';
import { DatePipe, DecimalPipe, formatNumber } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  inject,
  Injector,
  OnInit,
  signal,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { Observable } from 'rxjs';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { Confirmation } from '../commun/confirmation';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { focaliserApresRendu } from '../commun/focus';
import { hhmm } from '../soutenances/disponibilites';
import { ROLES_JURY } from '../soutenances/planning.api';
import { enregistrer } from '../sujets/sujets.api';
import { AnnulerValidationDialog } from './annuler-validation-dialog';
import { DonneesPublierResultats, PublierResultatsDialog } from './publier-resultats-dialog';
import {
  PublicationFaite,
  ResultatJure,
  Resultats,
  ResultatsApi,
  ResultatsFiliere,
  ResultatSoutenance,
} from './resultats.api';

/**
 * « Résultats » (US-51) : le responsable de la filière, ou l'administrateur, suit la notation de chaque
 * soutenance et lit sa note finale une fois tout noté. Il la valide ensuite, ou annule sa validation
 * (US-52), sauf s'il siège, puis publie en une fois les résultats validés de la filière. Les règles sont provisoires (H-35 à H-42).
 */
@Component({
  selector: 'app-resultats',
  imports: [
    DatePipe,
    DecimalPipe,
    MatButtonModule,
    MatIconModule,
    Chargement,
    EnTeteCarte,
    EtatVide,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './resultats.html',
  styleUrls: ['../admin/structure/structure.scss', './resultats.scss'],
})
export class PageResultats implements OnInit {
  private readonly api = inject(ResultatsApi);
  private readonly annonceur = inject(LiveAnnouncer);
  private readonly confirmation = inject(Confirmation);
  private readonly dialogue = inject(MatDialog);
  private readonly injector = inject(Injector);
  private readonly hote = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly resultats = signal<Resultats | null>(null);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);
  /** Soutenance dont le procès-verbal est en cours de création. */
  protected readonly enCreation = signal<number | null>(null);
  /** Soutenance dont la validation, ou son annulation, est en cours d'envoi. */
  protected readonly enDecision = signal<number | null>(null);
  protected readonly refus = signal<{ id: number; message: string } | null>(null);
  /** Filière dont les résultats sont en cours de publication. */
  protected readonly enPublication = signal<number | null>(null);
  /** Issue de la dernière publication, affichée sous le titre de la filière. */
  protected readonly publication = signal<{
    filiereId: number;
    message: string;
    refusee: boolean;
  } | null>(null);
  protected readonly hhmm = hhmm;
  protected readonly roles = ROLES_JURY;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.resultats().subscribe({
      next: (r) => {
        this.chargement.set(false);
        this.resultats.set(r);
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  /** Télécharge le procès-verbal ; un refus (une note effacée entre-temps…) s'affiche sous la soutenance. */
  protected procesVerbal(s: ResultatSoutenance): void {
    if (this.enCreation() !== null) {
      return;
    }
    this.enCreation.set(s.id);
    this.refus.set(null);
    this.api.procesVerbal(s.id).subscribe({
      next: (fichier) => {
        this.enCreation.set(null);
        enregistrer(fichier);
        this.annonceur.announce(`Procès-verbal de ${s.projet} téléchargé.`, 'polite');
      },
      error: (e: unknown) => {
        this.enCreation.set(null);
        this.refuser(s, e);
      },
    });
  }

  /** Valider demande une confirmation qui rappelle la note finale et ses conséquences. */
  protected valider(s: ResultatSoutenance): void {
    const note = formatNumber(s.noteFinale!, 'fr', '1.2-2');
    this.confirmation
      .demander({
        titre: 'Valider les notes',
        message:
          `Projet « ${s.projet} », note finale : ${note} / 20.\n\n` +
          'Après la validation, les membres du jury ne pourront plus changer leurs notes. ' +
          'En cas d’erreur, vous pourrez annuler la validation avec un motif, jusqu’à la ' +
          'publication des résultats.',
        action: 'Valider les notes',
      })
      .subscribe((oui) => {
        if (oui) {
          this.decider(s, this.api.valider(s), `Notes de ${s.projet} validées.`);
        }
      });
  }

  protected annuler(s: ResultatSoutenance): void {
    this.dialogue
      .open<AnnulerValidationDialog, string, string>(AnnulerValidationDialog, {
        data: s.projet,
        maxWidth: '640px',
        width: '95vw',
        autoFocus: '.garder',
      })
      .afterClosed()
      .subscribe((motif) => {
        if (motif) {
          this.decider(
            s,
            this.api.annulerValidation(s, motif),
            `Validation de ${s.projet} annulée.`,
          );
        }
      });
  }

  /** Le dialogue montre ce qui sera publié, et renvoie la liste que l'utilisateur a vue. */
  protected publier(f: ResultatsFiliere): void {
    if (this.enPublication() !== null) {
      return;
    }
    this.publication.set(null);
    this.dialogue
      .open<PublierResultatsDialog, DonneesPublierResultats, string>(PublierResultatsDialog, {
        data: { filiereId: f.filiereId, code: f.code },
        maxWidth: '640px',
        width: '95vw',
        autoFocus: '.renoncer',
      })
      .afterClosed()
      .subscribe((liste) => {
        if (liste) {
          this.envoyerPublication(f.filiereId, liste);
        }
      });
  }

  private envoyerPublication(filiereId: number, liste: string): void {
    this.enPublication.set(filiereId);
    this.api.publier(filiereId, liste).subscribe({
      next: (p) => this.terminerPublication(filiereId, bilanPublication(p), false),
      error: (e: unknown) => this.terminerPublication(filiereId, messageErreurApi(e), true),
    });
  }

  /** Publiés ou refusés, les résultats sont relus : la page montre leur état réel. */
  private terminerPublication(filiereId: number, message: string, refusee: boolean): void {
    this.enPublication.set(null);
    this.publication.set({ filiereId, message, refusee });
    this.relire();
    this.focaliser(`#publication-${filiereId}`);
  }

  /** Le bouton cliqué disparaît après un succès : le focus va sur l'état de la soutenance. */
  private decider(
    s: ResultatSoutenance,
    envoi: Observable<ResultatSoutenance>,
    annonce: string,
  ): void {
    if (this.enDecision() !== null) {
      return;
    }
    this.enDecision.set(s.id);
    this.refus.set(null);
    envoi.subscribe({
      next: (maj) => {
        this.enDecision.set(null);
        this.remplacer(maj);
        this.annonceur.announce(annonce, 'polite');
        this.focaliser(`#etat-${s.id}`);
      },
      error: (e: unknown) => {
        this.enDecision.set(null);
        this.refuser(s, e);
      },
    });
  }

  /**
   * Un refus s'affiche sous la soutenance, et la page se met à jour : elle ne garde pas une note
   * finale dépassée. Si cette relecture échoue, l'erreur propose de réessayer.
   */
  private refuser(s: ResultatSoutenance, e: unknown): void {
    this.refus.set({ id: s.id, message: messageErreurApi(e) });
    this.relire();
    this.focaliser(`#refus-${s.id}`);
  }

  private relire(): void {
    this.api.resultats().subscribe({
      next: (r) => this.resultats.set(r),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  private remplacer(maj: ResultatSoutenance): void {
    this.resultats.update(
      (r) =>
        r && {
          ...r,
          filieres: r.filieres.map((f) => ({
            ...f,
            soutenances: f.soutenances.map((s) => (s.id === maj.id ? maj : s)),
          })),
        },
    );
  }

  private focaliser(selecteur: string): void {
    focaliserApresRendu(
      this.injector,
      () => this.hote.nativeElement.querySelector<HTMLElement>(selecteur) ?? undefined,
    );
  }

  /** « 2 notes finales sur 5 soutenances, 1 validée, 0 publiée », pour situer la filière d'un coup d'œil. */
  protected bilan(f: ResultatsFiliere): string {
    const total = f.soutenances.length;
    const faites = f.soutenances.filter((s) => s.noteFinale !== null).length;
    const validees = f.soutenances.filter((s) => s.validation !== null).length;
    const publiees = f.soutenances.filter((s) => s.validation?.publieeLe).length;
    return (
      `${faites} ${faites > 1 ? 'notes finales' : 'note finale'} sur ${total} soutenance${total > 1 ? 's' : ''}` +
      `, ${validees} validée${validees > 1 ? 's' : ''}, ${publiees} publiée${publiees > 1 ? 's' : ''}`
    );
  }

  /** Les jurés dont il manque au moins une note. */
  protected attendus(s: ResultatSoutenance, f: ResultatsFiliere): ResultatJure[] {
    return s.jury.filter((j) => j.notesSaisies < f.criteres.length);
  }

  /** Les jurés dont le serveur a envoyé les notes : tous, seulement soi, ou personne. */
  protected detail(s: ResultatSoutenance): ResultatJure[] {
    return s.jury.filter((j) => j.notes !== null);
  }
}

/** « 2 résultats publiés. 3 étudiants prévenus… », et les étudiants à prévenir autrement. */
function bilanPublication(p: PublicationFaite): string {
  const s = (n: number) => (n > 1 ? 's' : '');
  const bilan =
    `${p.publies} résultat${s(p.publies)} publié${s(p.publies)}. ` +
    `${p.prevenus} étudiant${s(p.prevenus)} prévenu${s(p.prevenus)} par notification et par e-mail.`;
  return p.nonPrevenus.length === 0
    ? bilan
    : `${bilan} Compte désactivé, à prévenir autrement : ${p.nonPrevenus.join(', ')}.`;
}
