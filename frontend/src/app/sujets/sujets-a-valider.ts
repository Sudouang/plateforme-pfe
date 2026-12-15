import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { SujetAValider, SujetsApi } from './sujets.api';

/** « Sujets à valider » : les sujets soumis pour les filières du responsable connecté (US-16). */
@Component({
  selector: 'app-sujets-a-valider',
  imports: [DatePipe, RouterLink, MatButtonModule],
  templateUrl: './sujets-a-valider.html',
  styleUrls: ['../admin/structure/structure.scss', './sujets.scss'],
})
export class SujetsAValider implements OnInit {
  private readonly api = inject(SujetsApi);

  protected readonly sujets = signal<SujetAValider[]>([]);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.aValider().subscribe({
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
