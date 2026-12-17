import { DatePipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { messageErreurApi } from '../admin/messages';
import { AuthService } from '../core/auth/auth.service';
import { JalonVue, JalonsApi, MesJalons as Suivi } from './jalons.api';

/** Nombre de jours entre aujourd'hui (heure locale) et une date aaaa-mm-jj. */
export function joursAvant(date: string, maintenant: Date = new Date()): number {
  const [a, m, j] = date.split('-').map(Number);
  const cible = Date.UTC(a, m - 1, j);
  const jour = Date.UTC(maintenant.getFullYear(), maintenant.getMonth(), maintenant.getDate());
  return Math.round((cible - jour) / 86_400_000);
}

/**
 * « Jalons » : l'étudiant voit les jalons de sa filière, l'encadrant ceux des filières des projets
 * qu'il suit (US-26). La prochaine échéance est mise en avant.
 */
@Component({
  selector: 'app-mes-jalons',
  imports: [DatePipe, MatButtonModule],
  templateUrl: './mes-jalons.html',
  styleUrls: ['../admin/structure/structure.scss', './mes-jalons.scss'],
})
export class MesJalons implements OnInit {
  private readonly api = inject(JalonsApi);
  private readonly auth = inject(AuthService);

  protected readonly suivi = signal<Suivi | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly etudiant = computed(() => this.auth.utilisateur()?.role === 'ETUDIANT');

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.mesJalons().subscribe({
      next: (s) => this.suivi.set(s),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  /** Le premier jalon dont la date n'est pas passée. */
  protected prochain(jalons: JalonVue[]): JalonVue | undefined {
    return jalons.find((j) => !j.passe);
  }

  protected echeance(j: JalonVue): string {
    const n = joursAvant(j.dateLimite);
    if (n <= 0) {
      return "aujourd'hui";
    }
    return n === 1 ? 'demain' : `dans ${n} jours`;
  }
}
