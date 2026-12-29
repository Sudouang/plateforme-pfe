import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  OnInit,
  signal,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Chargement } from '../../commun/chargement';
import { focaliserApresRendu } from '../../commun/focus';
import { Annee } from '../../core/annee/annee-active.service';
import { messageErreurApi } from '../messages';
import { AnneesApi, ControleAnnee } from './annees.api';
import { Constats } from './constats';

/**
 * « Archiver l'année » (US-54) : nomme ce qui empêche d'archiver, puis ce qui resterait en l'état. Comme
 * rien ne permet de revenir en arrière, l'administrateur recopie le libellé de l'année. Après un refus, le
 * contrôle est relu et le libellé vidé : l'administrateur confirme toujours la liste qu'il a sous les yeux.
 */
@Component({
  selector: 'app-archiver-annee-dialog',
  imports: [
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    Chargement,
    Constats,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './archiver-annee-dialog.html',
  styleUrls: ['../structure/dialogues.scss', './dialogues-annee.scss'],
})
export class ArchiverAnneeDialog implements OnInit {
  private readonly api = inject(AnneesApi);
  private readonly injector = inject(Injector);
  private readonly alerte = viewChild<ElementRef<HTMLElement>>('alerte');
  private readonly ref = inject(MatDialogRef<ArchiverAnneeDialog, Annee>);
  protected readonly annee = inject<Annee>(MAT_DIALOG_DATA);
  protected readonly controle = signal<ControleAnnee | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly saisie = signal('');
  protected readonly possible = computed(() => {
    const c = this.controle();
    return !!c && c.conditions.length === 0 && c.blocages.length === 0;
  });
  protected readonly recopie = computed(() => this.saisie().trim() === this.annee.libelle);

  ngOnInit(): void {
    this.controler();
  }

  protected saisir(e: Event): void {
    this.saisie.set((e.target as HTMLInputElement).value);
  }

  protected archiver(e: Event, c: ControleAnnee): void {
    e.preventDefault();
    if (!this.recopie() || this.enCours()) {
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    this.api.archiver(this.annee.id, this.saisie().trim(), c.liste).subscribe({
      next: (a) => this.ref.close(a),
      error: (err: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(err));
        if (err instanceof HttpErrorResponse && err.status === 409) {
          this.saisie.set('');
        }
        // Le message est en haut, le bouton en bas : le focus fait défiler jusqu'au message.
        focaliserApresRendu(this.injector, () => this.alerte()?.nativeElement);
        this.controler();
      },
    });
  }

  private controler(): void {
    this.api.controle(this.annee.id).subscribe({
      next: (c) => this.controle.set(c),
      error: (e: unknown) => {
        this.controle.set(null);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
