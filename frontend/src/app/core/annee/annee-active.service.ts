import { HttpClient } from '@angular/common/http';
import { inject, Injectable, signal } from '@angular/core';

export interface Annee {
  id: number;
  libelle: string;
  dateDebut: string;
  dateFin: string;
  active: boolean;
  /** US-54 : date de l’archivage ; une année archivée ne change plus. */
  archiveeLe?: string | null;
}

/**
 * Année universitaire active (US-13), lisible sans connexion : affichée sur la page de
 * connexion et dans la barre d'outils. Chargée au démarrage, rechargée après un changement.
 */
@Injectable({ providedIn: 'root' })
export class AnneeActive {
  private readonly http = inject(HttpClient);
  private readonly valeur = signal<Annee | null>(null);

  readonly annee = this.valeur.asReadonly();

  charger(): void {
    // 204 (aucune année active) → corps null.
    this.http.get<Annee | null>('/api/annees/active').subscribe({
      next: (a) => this.valeur.set(a),
      error: () => this.valeur.set(null),
    });
  }
}
