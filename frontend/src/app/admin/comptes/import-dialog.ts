import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { messageErreurApi } from '../messages';
import { StructureApi } from '../structure/structure.api';
import { ComptesApi, RapportImport } from './comptes.api';
import { Chargement } from '../../commun/chargement';
import { Etiquette } from '../../commun/etiquette';

export const COLONNES_IMPORT = ['nom', 'prenom', 'email', 'matricule', 'filiere'];

/**
 * Import d'étudiants depuis un CSV (US-12). Le fichier est d'abord analysé sans rien créer ;
 * le bouton d'import n'apparaît que si toutes les lignes sont valides. Le dialogue se ferme
 * avec le nombre d'étudiants créés.
 */
@Component({
  selector: 'app-import-dialog',
  imports: [MatButtonModule, MatDialogModule, MatIconModule, Chargement, Etiquette],
  templateUrl: './import-dialog.html',
  styleUrls: ['../structure/dialogues.scss', './import-dialog.scss'],
})
export class ImportDialog {
  private readonly api = inject(ComptesApi);
  private readonly ref = inject(MatDialogRef<ImportDialog, number>);

  protected readonly colonnes = COLONNES_IMPORT;
  private readonly filieres = toSignal(inject(StructureApi).filieres(), { initialValue: [] });
  protected readonly codesFilieres = computed(() =>
    this.filieres()
      .filter((f) => f.actif)
      .map((f) => f.code),
  );

  protected readonly fichier = signal<File | null>(null);
  protected readonly rapport = signal<RapportImport | null>(null);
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
    const code = this.codesFilieres()[0] ?? 'GL';
    const contenu =
      '\uFEFF' +
      this.colonnes.join(';') +
      '\r\n' +
      `Mahamat;Abdel;abdel.mahamat@insta.td;${code}-2026-001;${code}\r\n`;
    const lien = document.createElement('a');
    lien.href = URL.createObjectURL(new Blob([contenu], { type: 'text/csv;charset=utf-8' }));
    lien.download = 'modele-import-etudiants.csv';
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
    this.api.importer(fichier, simulation).subscribe({
      next: (r) => {
        this.enCours.set(false);
        if (r.importe) {
          this.ref.close(r.etudiants.length);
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
