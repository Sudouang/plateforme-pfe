import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { Chargement } from '../../commun/chargement';
import { Annee } from '../../core/annee/annee-active.service';
import { messageErreurApi } from '../messages';
import { AnneesApi, Constat } from './annees.api';
import { Constats } from './constats';

export interface DonneesActiverAnnee {
  nouvelle: Annee;
  /** L'année quittée ; `null` si aucune n'est active. */
  actuelle: Annee | null;
}

/**
 * « Changer d'année active » (US-13, US-54) : les sujets, les plannings et les notes ne changent que
 * dans l'année active, le dialogue nomme donc ce qui reste à finir dans l'année quittée. C'est un avertissement : le bouton
 * reste disponible, même si la liste n'a pas pu être lue.
 */
@Component({
  selector: 'app-activer-annee-dialog',
  imports: [MatButtonModule, MatDialogModule, MatIconModule, Chargement, Constats],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Changer d'année active</h2>
    <mat-dialog-content class="champs" tabindex="0" role="region" aria-label="Changement d'année">
      @if (data.actuelle; as actuelle) {
        <p class="message">
          Rendre {{ data.nouvelle.libelle }} active ? {{ actuelle.libelle }} ne le sera plus : les
          nouveaux sujets, vœux et soutenances seront rattachés à {{ data.nouvelle.libelle }}.
        </p>
        <p class="message">
          Les sujets en attente, les plannings, les notes et les résultats de
          {{ actuelle.libelle }} ne pourront plus changer, sauf si vous la rendez de nouveau active.
        </p>
        @if (erreur(); as message) {
          <p class="erreur" role="alert">
            Ce qui reste à finir dans {{ actuelle.libelle }} n'a pas pu être vérifié : {{ message }}
          </p>
        } @else if (reste(); as r) {
          @if (r.length > 0) {
            <p class="attention">
              <mat-icon aria-hidden="true">warning</mat-icon>
              <span> Il reste des points à finir dans {{ actuelle.libelle }}. </span>
            </p>
            <h3>À finir dans {{ actuelle.libelle }}</h3>
            <app-constats [constats]="r" />
          } @else {
            <p class="note">Rien ne reste à finir dans {{ actuelle.libelle }}.</p>
          }
        } @else {
          <app-chargement />
        }
      } @else {
        <p class="message">Rendre {{ data.nouvelle.libelle }} active ?</p>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" class="renoncer" [mat-dialog-close]="false">Annuler</button>
      <button
        mat-flat-button
        type="button"
        class="confirmer"
        [mat-dialog-close]="true"
        [disabled]="!!data.actuelle && !reste() && !erreur()"
      >
        Rendre active
      </button>
    </mat-dialog-actions>
  `,
  styleUrls: ['../structure/dialogues.scss', './dialogues-annee.scss'],
})
export class ActiverAnneeDialog implements OnInit {
  private readonly api = inject(AnneesApi);
  protected readonly data = inject<DonneesActiverAnnee>(MAT_DIALOG_DATA);
  protected readonly reste = signal<Constat[] | null>(null);
  protected readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    if (this.data.actuelle) {
      this.api.controle(this.data.actuelle.id).subscribe({
        next: (c) => this.reste.set([...c.blocages, ...c.avertissements]),
        error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
      });
    }
  }
}
