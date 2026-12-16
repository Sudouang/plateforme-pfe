import { DecimalPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { messageErreurApi } from '../admin/messages';
import { AffectationApi, RapportMoyennes } from './affectation.api';

export interface DonneesImportMoyennes {
  filiereId: number;
  code: string;
}

/**
 * Import des moyennes d'une filière depuis un CSV (US-23). Le fichier est d'abord analysé sans
 * rien enregistrer ; le bouton d'import n'apparaît que si toutes les lignes sont valides. Le
 * dialogue se ferme avec le nombre de moyennes enregistrées.
 */
@Component({
  selector: 'app-import-moyennes-dialog',
  imports: [DecimalPipe, MatButtonModule, MatDialogModule, MatIconModule, MatProgressBarModule],
  templateUrl: './import-moyennes-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', '../admin/comptes/import-dialog.scss'],
})
export class ImportMoyennesDialog {
  private readonly api = inject(AffectationApi);
  private readonly ref = inject(MatDialogRef<ImportMoyennesDialog, number>);
  protected readonly donnees = inject<DonneesImportMoyennes>(MAT_DIALOG_DATA);

  protected readonly fichier = signal<File | null>(null);
  protected readonly rapport = signal<RapportMoyennes | null>(null);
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

  /** Modèle prêt à remplir, avec BOM et « ; » pour qu'Excel en français l'ouvre correctement. */
  protected telechargerModele(): void {
    const contenu =
      '﻿matricule;nom;moyenne\r\n' + `${this.donnees.code}-2026-001;Mahamat Abdel;12,50\r\n`;
    const lien = document.createElement('a');
    lien.href = URL.createObjectURL(new Blob([contenu], { type: 'text/csv;charset=utf-8' }));
    lien.download = `modele-moyennes-${this.donnees.code}.csv`;
    lien.click();
    URL.revokeObjectURL(lien.href);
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
    this.api.importer(this.donnees.filiereId, fichier, simulation).subscribe({
      next: (r) => {
        this.enCours.set(false);
        if (r.importe) {
          this.ref.close(r.moyennes.length);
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
