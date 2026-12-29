import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { EtatVide } from '../commun/etat-vide';
import { GrilleEvaluationApi, Grilles } from './grille-evaluation.api';
import { GrilleFiliereCarte } from './grille-filiere';

/**
 * « Grille d'évaluation » (US-49) : le responsable de la filière, ou l'administrateur, fixe les
 * critères de l'année active et leur pondération. Chaque filière a sa carte, enregistrée à part.
 */
@Component({
  selector: 'app-grilles-evaluation',
  imports: [MatButtonModule, Chargement, EtatVide, GrilleFiliereCarte],
  templateUrl: './grilles-evaluation.html',
  styleUrl: '../admin/structure/structure.scss',
})
export class GrillesEvaluation implements OnInit {
  private readonly api = inject(GrilleEvaluationApi);

  protected readonly grilles = signal<Grilles | null>(null);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.grilles().subscribe({
      next: (g) => {
        this.grilles.set(g);
        this.chargement.set(false);
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
