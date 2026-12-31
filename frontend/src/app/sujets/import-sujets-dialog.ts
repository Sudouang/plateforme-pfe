import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { messageErreurApi } from '../admin/messages';
import { enregistrer, RapportImportSujets, SujetsApi } from './sujets.api';
import { Chargement } from '../commun/chargement';
import { SujetsProches } from './sujets-proches';

/** Colonnes obligatoires du modèle, dans l'ordre (Technologies et Prérequis sont facultatives). */
export const COLONNES_SUJETS = [
  'Titre',
  'Encadrant (e-mail)',
  'Domaine',
  'Étudiants',
  'Filières',
  'Description',
  'Objectifs',
];

/**
 * Import de sujets depuis un classeur Excel par le responsable de filière (US-18). Le fichier
 * est d'abord analysé sans rien créer ; le bouton d'import n'apparaît que si toutes les lignes
 * sont valides. Le dialogue se ferme avec le nombre de sujets créés.
 */
@Component({
  selector: 'app-import-sujets-dialog',
  imports: [MatButtonModule, MatDialogModule, MatIconModule, Chargement, SujetsProches],
  templateUrl: './import-sujets-dialog.html',
  styleUrls: [
    '../admin/structure/dialogues.scss',
    '../admin/comptes/import-dialog.scss',
    './import-sujets-dialog.scss',
  ],
})
export class ImportSujetsDialog {
  private readonly api = inject(SujetsApi);
  private readonly ref = inject(MatDialogRef<ImportSujetsDialog, number>);

  protected readonly colonnes = COLONNES_SUJETS;
  protected readonly fichier = signal<File | null>(null);
  protected readonly rapport = signal<RapportImportSujets | null>(null);
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected choisir(evenement: Event): void {
    const champ = evenement.target as HTMLInputElement;
    const fichier = champ.files?.[0];
    champ.value = ''; // pour pouvoir choisir à nouveau le même fichier une fois corrigé
    if (!fichier) {
      return;
    }
    this.fichier.set(fichier);
    this.envoyer(true);
  }

  protected importer(): void {
    this.envoyer(false);
  }

  protected telechargerModele(): void {
    this.erreur.set(null);
    this.api.telecharger('modele').subscribe({
      next: (f) => enregistrer(f),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected titreDeLigne(r: RapportImportSujets, ligne: number): string {
    return r.sujets.find((s) => s.ligne === ligne)?.titre ?? '';
  }

  private envoyer(simulation: boolean): void {
    const fichier = this.fichier();
    if (!fichier) {
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    if (simulation) {
      this.rapport.set(null);
    }
    this.api.importer(fichier, simulation).subscribe({
      next: (r) => {
        this.enCours.set(false);
        if (r.importe) {
          this.ref.close(r.sujets.length);
        } else {
          this.rapport.set(r);
        }
      },
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
