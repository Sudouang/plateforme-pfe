import { Component, inject, OnInit, signal } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '../core/auth/auth.service';
import { SanteService } from '../core/sante.service';
import { TableauEncadrantComponent } from '../tableau/tableau-encadrant';
import { TableauEtudiantComponent } from '../tableau/tableau-etudiant';

type EtatApi = 'verification' | 'disponible' | 'indisponible';

/**
 * Page d'accueil : le tableau de bord de l'étudiant (US-34) ou de l'encadrant (US-35 : enseignant,
 * responsable de filière, encadrant externe) ; pour l'administrateur, en attendant son tableau de
 * bord, un message de bienvenue qui vérifie que l'API répond.
 */
@Component({
  selector: 'app-accueil',
  imports: [MatCardModule, MatIconModule, TableauEncadrantComponent, TableauEtudiantComponent],
  templateUrl: './accueil.html',
  styleUrl: './accueil.scss',
})
export class Accueil implements OnInit {
  private readonly sante = inject(SanteService);
  private readonly auth = inject(AuthService);
  protected readonly utilisateur = this.auth.utilisateur;
  protected readonly etat = signal<EtatApi>('verification');
  protected readonly estEtudiant = this.auth.aLeRole('ETUDIANT');
  protected readonly estEncadrant = this.auth.aLeRole(
    'ENSEIGNANT',
    'RESPONSABLE',
    'ENCADRANT_EXTERNE',
  );

  ngOnInit(): void {
    if (this.estEtudiant || this.estEncadrant) {
      return;
    }
    this.sante.verifier().subscribe({
      next: (r) => this.etat.set(r.status === 'UP' ? 'disponible' : 'indisponible'),
      error: () => this.etat.set('indisponible'),
    });
  }
}
