import { DatePipe, NgTemplateOutlet } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { NavigationSkipped, Router, RouterLink } from '@angular/router';
import { filter } from 'rxjs';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { EtatVide } from '../commun/etat-vide';
import { Etiquette } from '../commun/etiquette';
import { focaliserApresRendu } from '../commun/focus';
import { AuthService } from '../core/auth/auth.service';
import { MonResultat } from '../evaluation/mon-resultat';
import { hhmm } from './disponibilites';
import { AnneePrecedente, MaSoutenance, MesSoutenancesApi } from './mes-soutenances.api';

/** « invité(e), encadrant du projet » → « Invité(e), encadrant du projet ». */
export function capitale(texte: string): string {
  return texte.charAt(0).toUpperCase() + texte.slice(1);
}

/**
 * « Mes soutenances » (US-48, H-29) : les soutenances de la personne connectée dans les plannings
 * publiés, avec les mêmes informations que sa convocation. Un brouillon ou une publication retirée
 * n'apparaît jamais, et la page ne dit pas qu'ils existent. L'étudiant y lit aussi son résultat, une
 * fois publié (US-53) ; il est chargé à part, pour ne jamais empêcher d'afficher la soutenance. Ses
 * années précédentes suivent, avec les mêmes règles (US-54).
 */
@Component({
  selector: 'app-mes-soutenances',
  imports: [
    DatePipe,
    NgTemplateOutlet,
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
  private readonly injector = inject(Injector);
  private readonly hote = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly soutenances = signal<MaSoutenance[] | null>(null);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly precedentes = signal<AnneePrecedente[]>([]);
  protected readonly erreurPrecedentes = signal<string | null>(null);
  protected readonly planifiees = computed(() =>
    (this.soutenances() ?? []).filter((s) => s.planifiee),
  );
  protected readonly nonPlanifiees = computed(() =>
    (this.soutenances() ?? []).filter((s) => !s.planifiee),
  );
  protected readonly etudiant = inject(AuthService).aLeRole('ETUDIANT');
  protected readonly hhmm = hhmm;
  protected readonly capitale = capitale;

  constructor() {
    // Ouvrir une notification qui mène à cette page, déjà affichée, ne la recrée pas : on la relit.
    inject(Router)
      .events.pipe(
        filter((e) => e instanceof NavigationSkipped),
        takeUntilDestroyed(),
      )
      .subscribe(() => {
        // Les cartes sont retirées puis recréées : chacune relit aussi son résultat.
        this.precedentes.set([]);
        this.toutCharger();
      });
  }

  ngOnInit(): void {
    this.toutCharger();
  }

  private toutCharger(): void {
    this.charger();
    if (this.etudiant) {
      this.lirePrecedentes();
    }
  }

  /** Après « Réessayer », qui disparaît, le focus va sur ce qui l'a remplacé. */
  protected chargerPrecedentes(): void {
    this.lirePrecedentes(() =>
      focaliserApresRendu(this.injector, () => {
        const page = this.hote.nativeElement;
        return page.querySelector<HTMLElement>('#precedentes') ?? page.querySelector('h1')!;
      }),
    );
  }

  private lirePrecedentes(ensuite?: () => void): void {
    this.api.anneesPrecedentes().subscribe({
      next: (liste) => {
        this.erreurPrecedentes.set(null);
        this.precedentes.set(liste);
        ensuite?.();
      },
      error: (e: unknown) => this.erreurPrecedentes.set(messageErreurApi(e)),
    });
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
