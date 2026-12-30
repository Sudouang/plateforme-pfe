import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Observable } from 'rxjs';
import { messageErreurApi } from '../admin/messages';
import { normaliser } from '../binome/binome.api';
import { Chargement } from '../commun/chargement';
import { Confirmation } from '../commun/confirmation';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { Etiquette } from '../commun/etiquette';
import { AnterieurDialog } from './anterieur-dialog';
import { ReprendreDialog } from './reprendre-dialog';
import {
  AReprendre,
  DejaSoutenu,
  FiliereReprise,
  Repris,
  Reprises as ListeReprises,
  ReprisesApi,
} from './reprises.api';

/** Au-delà, la page demande de préciser la recherche : la liste s'allonge chaque année. */
const MAX_SOUTENUS = 10;

/**
 * « Projets repris » (US-80) : le responsable de filière ou l'administrateur reprend dans l'année active
 * un projet qui n'a pas été soutenu, et peut annuler une reprise tant que personne n'a travaillé dessus.
 * Il ajoute aussi un projet commencé avant la plateforme et réinscrit un étudiant qui a déjà soutenu.
 */
@Component({
  selector: 'app-reprises',
  imports: [
    DatePipe,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    Chargement,
    EnTeteCarte,
    EtatVide,
    Etiquette,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './reprises.html',
  styleUrls: ['../admin/structure/structure.scss', './reprises.scss'],
})
export class Reprises implements OnInit {
  private readonly api = inject(ReprisesApi);
  private readonly dialogue = inject(MatDialog);
  private readonly confirmation = inject(Confirmation);
  private readonly notification = inject(MatSnackBar);

  protected readonly liste = signal<ListeReprises | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly recherche = signal('');
  /** Ceux qui correspondent à la recherche ; les réinscrits d'abord, pour les retrouver sans chercher. */
  protected readonly soutenus = computed(() => {
    const texte = normaliser(this.recherche());
    const tous = (this.liste()?.dejaSoutenus ?? []).filter((e) =>
      normaliser(`${e.nom} ${e.matricule} ${e.filiere}`).includes(texte),
    );
    return [...tous.filter((e) => e.dansLesListes), ...tous.filter((e) => !e.dansLesListes)];
  });
  protected readonly max = MAX_SOUTENUS;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.liste().subscribe({
      next: (l) => this.liste.set(l),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected reprendre(p: AReprendre): void {
    this.dialogue
      .open<ReprendreDialog, number, ListeReprises>(ReprendreDialog, {
        data: p.projetId,
        width: 'min(620px, calc(100vw - 32px))',
        maxWidth: '100vw',
      })
      .afterClosed()
      .subscribe((l) => {
        if (l) {
          this.liste.set(l);
          this.annoncer(`« ${p.titre} » est repris en ${l.annee}.`);
        }
      });
  }

  /** « Ajouter un projet d'avant la plateforme ». */
  protected ajouter(l: ListeReprises): void {
    this.dialogue
      .open<AnterieurDialog, FiliereReprise[], ListeReprises>(AnterieurDialog, {
        data: l.filieres,
        width: 'min(620px, calc(100vw - 32px))',
        maxWidth: '100vw',
      })
      .afterClosed()
      .subscribe((suivante) => {
        if (suivante) {
          this.liste.set(suivante);
          this.annoncer(`Le projet continue en ${suivante.annee}.`);
        }
      });
  }

  protected reinscrire(e: DejaSoutenu, annee: string): void {
    this.confirmation
      .demander({
        titre: 'Réinscrire cette année',
        message:
          `${e.nom} revient dans les listes de ${annee} et prendra un nouveau sujet, seul ou en binôme. ` +
          `Son projet de ${e.annee} et son résultat ne changent pas. Un e-mail et une notification l'en ` +
          'préviendront.',
        action: 'Réinscrire',
      })
      .subscribe((oui) => {
        if (oui) {
          this.envoyer(
            this.api.reinscrire(e.etudiantId),
            `${e.nom} est de nouveau dans les listes.`,
          );
        }
      });
  }

  protected annulerReinscription(e: DejaSoutenu): void {
    this.confirmation
      .demander({
        titre: 'Annuler la réinscription',
        message:
          `${e.nom} sort de nouveau des listes de cette année : binômes, vœux, affectation, moyennes et ` +
          "statistiques. Un e-mail et une notification l'en préviendront.",
        action: "Confirmer l'annulation",
        danger: true,
      })
      .subscribe((oui) => {
        if (oui) {
          this.envoyer(
            this.api.annulerReinscription(e.etudiantId),
            'La réinscription est annulée.',
          );
        }
      });
  }

  private envoyer(demande: Observable<ListeReprises>, message: string): void {
    this.enCours.set(true);
    this.erreur.set(null);
    demande.subscribe({
      next: (l) => {
        this.enCours.set(false);
        this.liste.set(l);
        this.annoncer(message);
      },
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  private annoncer(message: string): void {
    this.notification.open(message, 'OK', { duration: 6000 });
  }

  protected annuler(p: Repris): void {
    this.confirmation
      .demander({
        titre: 'Annuler la reprise',
        message:
          `« ${p.titre} » (${p.etudiants.join(' et ')}) ne sera plus un projet de cette année. ` +
          (p.anterieur
            ? 'Vous devrez remplir de nouveau le formulaire pour le retrouver. '
            : `Le projet de ${p.anneeOrigine} reste inchangé et pourra être repris de nouveau. `) +
          'Les vœux et les invitations supprimés par la reprise ne reviennent pas. ' +
          "Les étudiants et l'encadrant seront prévenus.",
        action: "Confirmer l'annulation",
        danger: true,
      })
      .subscribe((oui) => {
        if (oui) {
          this.envoyer(this.api.annuler(p.projetId), 'La reprise est annulée.');
        }
      });
  }
}
