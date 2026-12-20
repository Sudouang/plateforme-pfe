import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { STATUTS, SujetResume, SujetsApi } from './sujets.api';
import { Etiquette } from '../commun/etiquette';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { Chargement } from '../commun/chargement';

/** « Mes sujets » : les sujets proposés par l'enseignant connecté (US-14). */
@Component({
  selector: 'app-mes-sujets',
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
  templateUrl: './mes-sujets.html',
  styleUrls: ['../admin/structure/structure.scss', './sujets.scss'],
})
export class MesSujets implements OnInit {
  private readonly api = inject(SujetsApi);

  protected readonly sujets = signal<SujetResume[]>([]);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);
  protected readonly statuts = STATUTS;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.mesSujets().subscribe({
      next: (s) => {
        this.sujets.set(s);
        this.chargement.set(false);
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
