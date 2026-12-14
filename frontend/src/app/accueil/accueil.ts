import { Component, inject, OnInit, signal } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '../core/auth/auth.service';
import { SanteService } from '../core/sante.service';

type EtatApi = 'verification' | 'disponible' | 'indisponible';

/** Page d'accueil provisoire : salue l'utilisateur et vérifie que l'API répond. */
@Component({
  selector: 'app-accueil',
  imports: [MatCardModule, MatIconModule],
  templateUrl: './accueil.html',
  styleUrl: './accueil.scss',
})
export class Accueil implements OnInit {
  private readonly sante = inject(SanteService);
  protected readonly utilisateur = inject(AuthService).utilisateur;
  protected readonly etat = signal<EtatApi>('verification');

  ngOnInit(): void {
    this.sante.verifier().subscribe({
      next: (r) => this.etat.set(r.status === 'UP' ? 'disponible' : 'indisponible'),
      error: () => this.etat.set('indisponible'),
    });
  }
}
