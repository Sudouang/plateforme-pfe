import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { EtatVide } from '../commun/etat-vide';
import { Etiquette } from '../commun/etiquette';
import { AuthService } from '../core/auth/auth.service';
import { MonResultat } from '../evaluation/mon-resultat';
import { hhmm } from './disponibilites';
import { MaSoutenance, MesSoutenancesApi } from './mes-soutenances.api';

/** « invité(e), encadrant du projet » → « Invité(e), encadrant du projet ». */
export function capitale(texte: string): string {
  return texte.charAt(0).toUpperCase() + texte.slice(1);
}

/**
 * « Mes soutenances » (US-48, H-29) : les soutenances de la personne connectée dans les plannings
 * publiés, avec les mêmes informations que sa convocation. Un brouillon ou une publication retirée
 * n'apparaît jamais, et la page ne dit pas qu'ils existent. L'étudiant y lit aussi son résultat, une
 * fois publié (US-53) ; il est chargé à part, pour ne jamais empêcher d'afficher la soutenance.
 */
@Component({
  selector: 'app-mes-soutenances',
  imports: [
    DatePipe,
    RouterLink,
    MatButtonModule,
    MatIconModule,
    Chargement,
    EtatVide,
    Etiquette,
    MonResultat,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './mes-soutenances.html',
  styleUrl: './mes-soutenances.scss',
})
export class MesSoutenances implements OnInit {
  private readonly api = inject(MesSoutenancesApi);

  protected readonly soutenances = signal<MaSoutenance[] | null>(null);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly planifiees = computed(() =>
    (this.soutenances() ?? []).filter((s) => s.planifiee),
  );
  protected readonly nonPlanifiees = computed(() =>
    (this.soutenances() ?? []).filter((s) => !s.planifiee),
  );
  protected readonly etudiant = inject(AuthService).aLeRole('ETUDIANT');
  protected readonly hhmm = hhmm;
  protected readonly capitale = capitale;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.mes().subscribe({
      next: (liste) => {
        this.soutenances.set(liste);
        this.chargement.set(false);
      },
      error: (e) => {
        this.erreur.set(messageErreurApi(e));
        this.chargement.set(false);
      },
    });
  }
}
