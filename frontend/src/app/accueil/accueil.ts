import { Component, inject, OnInit, signal } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '../core/auth/auth.service';
import { SanteService } from '../core/sante.service';
import { TableauEtudiantComponent } from '../tableau/tableau-etudiant';

type EtatApi = 'verification' | 'disponible' | 'indisponible';

/**
 * Page d'accueil : le tableau de bord pour l'étudiant (US-34) ; pour les autres rôles, en attendant
 * leurs tableaux de bord, un message de bienvenue qui vérifie que l'API répond.
 */
@Component({
  selector: 'app-accueil',
  imports: [MatCardModule, MatIconModule, TableauEtudiantComponent],
  templateUrl: './accueil.html',
  styleUrl: './accueil.scss',
})
export class Accueil implements OnInit {
  private readonly sante = inject(SanteService);
  private readonly auth = inject(AuthService);
  protected readonly utilisateur = this.auth.utilisateur;
  protected readonly etat = signal<EtatApi>('verification');
  protected readonly estEtudiant = this.auth.aLeRole('ETUDIANT');

  ngOnInit(): void {
    if (this.estEtudiant) {
      return;
    }
    this.sante.verifier().subscribe({
      next: (r) => this.etat.set(r.status === 'UP' ? 'disponible' : 'indisponible'),
      error: () => this.etat.set('indisponible'),
    });
  }
}
