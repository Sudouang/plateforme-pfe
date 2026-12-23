import { DatePipe } from '@angular/common';
import { Component, effect, inject, OnInit, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { messageErreurApi } from '../admin/messages';
import { Notification, NotificationsApi } from './notifications.api';
import { NotificationsService } from './notifications.service';
import { EtatVide } from '../commun/etat-vide';
import { Etiquette } from '../commun/etiquette';

export const TAILLE_PAGE = 20;

/**
 * « Notifications » (US-32) : toutes les notifications de l'utilisateur, les plus récentes
 * d'abord, par pages de vingt. Les lues sont gardées six mois après leur lecture.
 * Les non lues portent une étiquette « Nouvelle », pas seulement un fond coloré (US-68).
 */
@Component({
  selector: 'app-notifications',
  imports: [Etiquette, DatePipe, MatButtonModule, MatIconModule, EtatVide],
  templateUrl: './notifications.html',
  styleUrls: ['../admin/structure/structure.scss', './notifications.scss'],
})
export class Notifications implements OnInit {
  private readonly api = inject(NotificationsApi);
  protected readonly service = inject(NotificationsService);

  protected readonly liste = signal<Notification[] | null>(null);
  protected readonly suivante = signal(false);
  protected readonly erreur = signal<string | null>(null);
  private page = 0;

  constructor() {
    effect(() => {
      const n = this.service.recue();
      if (n) {
        untracked(() =>
          this.liste.update((l) => (l && !l.some((x) => x.id === n.id) ? [n, ...l] : l)),
        );
      }
    });
  }

  ngOnInit(): void {
    this.charger(0);
  }

  protected charger(page: number): void {
    this.erreur.set(null);
    this.api.liste(page, TAILLE_PAGE).subscribe({
      next: (m) => {
        this.page = page;
        this.service.nonLues.set(m.nonLues);
        this.suivante.set(m.suivante);
        // Une notification arrivée entre-temps décale les pages : on écarte les doublons.
        this.liste.update((l) => {
          const deja = page === 0 ? [] : (l ?? []);
          return [...deja, ...m.notifications.filter((n) => !deja.some((x) => x.id === n.id))];
        });
      },
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected plus(): void {
    this.charger(this.page + 1);
  }

  protected ouvrir(n: Notification): void {
    this.service.ouvrirNotification(n).subscribe({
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
