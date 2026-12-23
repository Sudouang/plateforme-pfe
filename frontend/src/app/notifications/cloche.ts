import { DatePipe } from '@angular/common';
import { Component, effect, inject, signal, untracked } from '@angular/core';
import { MatBadgeModule } from '@angular/material/badge';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { Notification, NotificationsApi } from './notifications.api';
import { NotificationsService } from './notifications.service';
import { EtatVide } from '../commun/etat-vide';
import { Chargement } from '../commun/chargement';
import { Etiquette } from '../commun/etiquette';

/** Nombre de notifications montrées dans le menu de la cloche. */
export const TAILLE_MENU = 10;

/** Libellé du compteur pour les lecteurs d'écran. */
export function libelleCloche(n: number): string {
  if (n === 0) {
    return 'Notifications, aucune non lue';
  }
  return `Notifications, ${n} non lue${n > 1 ? 's' : ''}`;
}

/**
 * Cloche de la barre d'en-tête (US-32) : le nombre de non lues en pastille, et au clic les
 * dix plus récentes. Ouvrir une notification la marque comme lue et mène à sa page. Les non lues
 * portent une étiquette « Nouvelle » (US-68).
 */
@Component({
  selector: 'app-cloche',
  imports: [
    Etiquette,
    DatePipe,
    MatBadgeModule,
    MatButtonModule,
    MatIconModule,
    MatMenuModule,
    RouterLink,
    EtatVide,
    Chargement,
  ],
  templateUrl: './cloche.html',
  styleUrl: './cloche.scss',
})
export class Cloche {
  private readonly api = inject(NotificationsApi);
  protected readonly service = inject(NotificationsService);

  protected readonly liste = signal<Notification[] | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly libelle = libelleCloche;

  constructor() {
    // Une notification arrivée pendant que le menu est chargé s'ajoute en tête.
    effect(() => {
      const n = this.service.recue();
      if (n) {
        untracked(() =>
          this.liste.update((l) =>
            l && !l.some((x) => x.id === n.id) ? [n, ...l].slice(0, TAILLE_MENU) : l,
          ),
        );
      }
    });
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.liste(0, TAILLE_MENU).subscribe({
      next: (m) => {
        this.liste.set(m.notifications);
        this.service.nonLues.set(m.nonLues);
      },
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected ouvrir(n: Notification): void {
    this.service.ouvrirNotification(n).subscribe({
      next: () =>
        this.liste.update((l) => l?.map((x) => (x.id === n.id ? { ...x, lue: true } : x)) ?? l),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected toutMarquerLu(): void {
    this.service.toutMarquerLu().subscribe({
      next: () => this.liste.update((l) => l?.map((x) => ({ ...x, lue: true })) ?? l),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }
}
