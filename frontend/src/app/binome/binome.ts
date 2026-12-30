import { DatePipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import {
  MatAutocompleteModule,
  MatAutocompleteSelectedEvent,
} from '@angular/material/autocomplete';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Observable } from 'rxjs';
import { messageErreurApi } from '../admin/messages';
import { BinomeApi, Etudiant, InvitationVue, MOTIF_MAX, MonBinome, normaliser } from './binome.api';
import { DejaSoutenu } from '../commun/deja-soutenu';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { Etiquette, EtatEtiquette } from '../commun/etiquette';
import { EtatVide } from '../commun/etat-vide';
import { Confirmation } from '../commun/confirmation';

/** L'état du groupe, en étiquette de la charte (US-67) : icône et texte, jamais la couleur seule. */
export function etatGroupe(e: MonBinome): { etat: EtatEtiquette; libelle: string; icone: string } {
  if (e.complet) {
    return { etat: 'succes', libelle: 'Binôme formé', icone: 'group' };
  }
  if (e.invitationEnvoyee) {
    return { etat: 'info', libelle: 'Invitation en attente', icone: 'schedule_send' };
  }
  if (!e.binomesAutorises || e.reprisDe) {
    return { etat: 'neutre', libelle: 'PFE réalisé seul', icone: 'person' };
  }
  return { etat: 'neutre', libelle: 'Sans binôme', icone: 'person' };
}

/**
 * « Mon binôme » : l'étudiant invite un camarade de sa filière (US-20), suit son invitation, et
 * accepte ou refuse celles qu'il a reçues (US-21). État du groupe en étiquette : US-67.
 */
@Component({
  selector: 'app-binome',
  imports: [
    DatePipe,
    MatAutocompleteModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    DejaSoutenu,
    EnTeteCarte,
    Etiquette,
    EtatVide,
  ],
  templateUrl: './binome.html',
  styleUrls: ['../admin/structure/structure.scss', './binome.scss'],
})
export class Binome implements OnInit {
  private readonly api = inject(BinomeApi);
  private readonly notification = inject(MatSnackBar);
  private readonly confirmation = inject(Confirmation);
  protected readonly etatGroupe = etatGroupe;

  protected readonly etat = signal<MonBinome | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly envoi = signal(false);
  protected readonly camarades = signal<Etudiant[]>([]);
  protected readonly recherche = signal('');
  protected readonly choisi = signal<Etudiant | null>(null);
  /** Invitation reçue dont l'étudiant rédige le refus. */
  protected readonly enRefus = signal<number | null>(null);
  protected readonly motif = signal('');
  protected readonly motifMax = MOTIF_MAX;

  /** Camarades dont le nom, le prénom ou le matricule contient le texte saisi. */
  protected readonly proposes = computed(() => {
    const texte = normaliser(this.recherche());
    return this.camarades().filter(
      (c) =>
        texte === '' || normaliser(`${c.prenom} ${c.nom} ${c.matricule ?? ''}`).includes(texte),
    );
  });

  /** L'étudiant peut inviter : pas encore de binôme et aucune invitation en attente. */
  protected readonly peutInviter = computed(() => {
    const e = this.etat();
    return e !== null && e.binomesAutorises && !e.complet && e.invitationEnvoyee === null;
  });

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.etat().subscribe({
      next: (e) => this.afficher(e),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected saisir(texte: string): void {
    this.recherche.set(texte);
    this.choisi.set(null);
  }

  protected choisir(evenement: MatAutocompleteSelectedEvent): void {
    const camarade = evenement.option.value as Etudiant;
    this.choisi.set(camarade);
    this.recherche.set(this.libelle(camarade));
  }

  protected libelle(c: Etudiant): string {
    return `${c.prenom} ${c.nom}`;
  }

  protected inviter(): void {
    const camarade = this.choisi();
    if (!camarade) {
      return;
    }
    this.envoi.set(true);
    this.erreur.set(null);
    this.api.inviter(camarade.id).subscribe({
      next: (e) => {
        this.envoi.set(false);
        this.afficher(e);
        this.notification.open(`Invitation envoyée à ${this.libelle(camarade)}.`, 'OK', {
          duration: 5000,
        });
      },
      error: (e: unknown) => {
        this.envoi.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  protected annuler(): void {
    this.envoi.set(true);
    this.erreur.set(null);
    this.api.annuler().subscribe({
      next: (e) => {
        this.envoi.set(false);
        this.afficher(e);
        this.notification.open('Invitation annulée.', 'OK', { duration: 5000 });
      },
      error: (e: unknown) => {
        this.envoi.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  /** Former le binôme est définitif : l'étudiant confirme, en sachant ce qui sera annulé. */
  protected accepter(i: InvitationVue): void {
    const e = this.etat();
    const nom = this.libelle(i.etudiant);
    let message =
      `Former un binôme avec ${nom} ? Ce choix est définitif pour l'année. ` +
      `Vos vœux éventuels et ceux de ${i.etudiant.prenom} seront effacés : ` +
      `vous classerez ensemble des sujets pour deux.`;
    const autres = (e?.invitationsRecues.length ?? 1) - 1 + (e?.invitationEnvoyee ? 1 : 0);
    if (autres > 0) {
      message += ` Vos autres invitations en attente seront annulées.`;
    }
    this.confirmation
      .demander({ titre: 'Former le binôme', message, action: 'Former le binôme', danger: true })
      .subscribe((oui) => {
        if (oui) {
          this.repondre(this.api.accepter(i.id), `Vous formez désormais un binôme avec ${nom}.`);
        }
      });
  }

  protected commencerRefus(i: InvitationVue): void {
    this.enRefus.set(i.id);
    this.motif.set('');
  }

  protected abandonnerRefus(): void {
    this.enRefus.set(null);
  }

  protected refuser(i: InvitationVue): void {
    this.repondre(
      this.api.refuser(i.id, this.motif()),
      `Invitation de ${this.libelle(i.etudiant)} déclinée.`,
    );
  }

  private repondre(requete: Observable<MonBinome>, succes: string): void {
    this.envoi.set(true);
    this.erreur.set(null);
    requete.subscribe({
      next: (e) => {
        this.envoi.set(false);
        this.enRefus.set(null);
        this.afficher(e);
        this.notification.open(succes, 'OK', { duration: 5000 });
      },
      error: (err: unknown) => {
        this.envoi.set(false);
        this.erreur.set(messageErreurApi(err));
        // L'invitation a pu être annulée entre-temps : on recharge l'état.
        this.charger();
      },
    });
  }

  private afficher(e: MonBinome): void {
    this.etat.set(e);
    this.recherche.set('');
    this.choisi.set(null);
    if (e.binomesAutorises && !e.complet && e.invitationEnvoyee === null) {
      this.api.camarades().subscribe({
        next: (c) => this.camarades.set(c),
        error: (err: unknown) => this.erreur.set(messageErreurApi(err)),
      });
    }
  }
}
