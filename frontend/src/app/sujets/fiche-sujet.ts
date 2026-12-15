import { DatePipe } from '@angular/common';
import { Component, inject, input, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { STATUTS, Sujet, SujetsApi } from './sujets.api';

/** Fiche d'un sujet (US-14). L'identifiant vient de l'URL /sujets/:id. */
@Component({
  selector: 'app-fiche-sujet',
  imports: [DatePipe, RouterLink, MatButtonModule, MatIconModule],
  templateUrl: './fiche-sujet.html',
  styleUrls: ['../admin/structure/structure.scss', './sujets.scss', './fiche-sujet.scss'],
})
export class FicheSujet implements OnInit {
  private readonly api = inject(SujetsApi);

  readonly id = input.required<string>();
  protected readonly sujet = signal<Sujet | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly statuts = STATUTS;

  ngOnInit(): void {
    this.api.consulter(Number(this.id())).subscribe({
      next: (s) => this.sujet.set(s),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }
}
