import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { ImportSujetsDialog } from './import-sujets-dialog';
import { enregistrer, FichierSujets, SujetAValider, SujetsApi } from './sujets.api';
import { Etiquette } from '../commun/etiquette';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { Chargement } from '../commun/chargement';

/**
 * « Sujets à valider » : les sujets soumis pour les filières du responsable connecté (US-16),
 * et ses fichiers : export Excel de suivi, catalogue PDF, import Excel (US-18).
 */
@Component({
  selector: 'app-sujets-a-valider',
  imports: [
    DatePipe,
    RouterLink,
    MatButtonModule,
    MatIconModule,
    Etiquette,
    EnTeteCarte,
    EtatVide,
    Chargement,
  ],
  templateUrl: './sujets-a-valider.html',
  styleUrls: ['../admin/structure/structure.scss', './sujets.scss'],
})
export class SujetsAValider implements OnInit {
  private readonly api = inject(SujetsApi);
  private readonly dialogue = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);

  protected readonly sujets = signal<SujetAValider[]>([]);
  /** Le nombre de sujets à comparer de chaque sujet qui en a (US-57). */
  protected readonly proches = signal<ReadonlyMap<number, number>>(new Map());
  protected readonly comparaisonEchouee = signal(false);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);
  /** Fichier en cours de préparation par le serveur, pour désactiver son bouton. */
  protected readonly telechargement = signal<FichierSujets | null>(null);

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.aValider().subscribe({
      next: (s) => {
        this.sujets.set(s);
        this.chargement.set(false);
        if (s.length > 0) {
          this.chercherProches();
        }
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  /** À part de la liste : si la comparaison échoue, les sujets restent là. */
  private chercherProches(): void {
    this.comparaisonEchouee.set(false);
    this.api.nombresDeProches().subscribe({
      next: (n) => this.proches.set(new Map(n.map((x) => [x.sujetId, x.nombre]))),
      error: () => this.comparaisonEchouee.set(true),
    });
  }

  protected telecharger(quoi: FichierSujets): void {
    this.telechargement.set(quoi);
    this.erreur.set(null);
    this.api.telecharger(quoi).subscribe({
      next: (f) => {
        this.telechargement.set(null);
        enregistrer(f);
      },
      error: (e: unknown) => {
        this.telechargement.set(null);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  protected importer(): void {
    this.dialogue
      .open(ImportSujetsDialog, { maxWidth: '95vw' })
      .afterClosed()
      .subscribe((nombre?: number) => {
        if (nombre) {
          this.snackBar.open(
            nombre > 1 ? `${nombre} sujets importés et validés.` : '1 sujet importé et validé.',
            'OK',
            { duration: 5000 },
          );
        }
      });
  }
}
