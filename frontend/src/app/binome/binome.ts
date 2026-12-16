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
import { messageErreurApi } from '../admin/messages';
import { BinomeApi, Etudiant, MonBinome, normaliser } from './binome.api';

/**
 * « Mon binôme » : l'étudiant invite un camarade de sa filière (US-20), suit son invitation et
 * voit celles qu'il a reçues.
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
  ],
  templateUrl: './binome.html',
  styleUrls: ['../admin/structure/structure.scss', './binome.scss'],
})
export class Binome implements OnInit {
  private readonly api = inject(BinomeApi);
  private readonly notification = inject(MatSnackBar);

  protected readonly etat = signal<MonBinome | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly envoi = signal(false);
  protected readonly camarades = signal<Etudiant[]>([]);
  protected readonly recherche = signal('');
  protected readonly choisi = signal<Etudiant | null>(null);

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
