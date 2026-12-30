import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  ElementRef,
  inject,
  Injector,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { ActivatedRoute, ParamMap, Params, Router, RouterLink } from '@angular/router';
import { distinctUntilChanged, map, Subscription } from 'rxjs';
import { BarreFiltres } from '../../commun/barre-filtres';
import { Chargement } from '../../commun/chargement';
import { EtatVide } from '../../commun/etat-vide';
import { focaliserApresRendu } from '../../commun/focus';
import { LIBELLES_ROLES } from '../../core/auth/auth.service';
import { messageErreurApi } from '../messages';
import {
  ACTIONS_JOURNAL,
  CriteresJournal,
  JournalApi,
  LIBELLES_ACTIONS,
  PageJournal,
} from './journal.api';

/** Les filtres de l'adresse (`?annee=3&action=SUJET_VALIDE&page=2`) ; une valeur invalide est ignorée. */
function criteresDe(p: ParamMap): CriteresJournal {
  const nombre = (nom: string) => {
    const valeur = p.get(nom) ?? '';
    return /^\d{1,9}$/.test(valeur) ? Number(valeur) : null;
  };
  const action = p.get('action');
  return {
    annee: nombre('annee'),
    action: action !== null && Object.hasOwn(LIBELLES_ACTIONS, action) ? action : null,
    page: nombre('page') || 1,
  };
}

/**
 * « Journal » (US-55) : l'administrateur lit qui a fait quoi et quand, la plus récente action d'abord.
 * Aucune note, aucune moyenne et aucun motif n'y figurent. Les filtres et la page sont dans l'adresse :
 * ils restent après un rechargement, et « Précédent » y revient.
 */
@Component({
  selector: 'app-journal',
  imports: [
    DatePipe,
    MatButtonModule,
    MatFormFieldModule,
    MatSelectModule,
    RouterLink,
    BarreFiltres,
    Chargement,
    EtatVide,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './journal.html',
  styleUrls: ['../structure/structure.scss', './journal.scss'],
})
export class PageDuJournal implements OnInit {
  private readonly api = inject(JournalApi);
  private readonly injector = inject(Injector);
  private readonly hote = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly routeur = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  /** Une seule lecture à la fois : une réponse en retard n'écrase jamais la dernière demandée. */
  private lectureEnCours?: Subscription;
  private pageLue: number | null = null;

  protected readonly criteres = toSignal(this.route.queryParamMap.pipe(map(criteresDe)), {
    requireSync: true,
  });
  protected readonly journal = signal<PageJournal | null>(null);
  /** Gardés pendant un chargement : les listes de choix ne disparaissent pas. */
  protected readonly annees = signal<PageJournal['annees']>([]);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected readonly groupes = ACTIONS_JOURNAL;
  protected readonly libelles = LIBELLES_ACTIONS;
  protected readonly roles = LIBELLES_ROLES;
  protected readonly etats = {
    ACTIVE: 'active',
    NON_ACTIVE: 'non active',
    ARCHIVEE: 'archivée',
  };
  /** Heure du Tchad, sans heure d'été. */
  protected readonly fuseau = '+0100';

  protected readonly choisie = computed(
    () => this.criteres().annee ?? this.annees().find((a) => a.etat === 'ACTIVE')?.id ?? null,
  );
  protected readonly filtre = computed(
    () => this.criteres().annee !== null || this.criteres().action !== null,
  );
  protected readonly pages = computed(() => {
    const j = this.journal();
    return j ? Math.max(1, Math.ceil(j.total / j.taille)) : 1;
  });
  protected readonly decompte = computed(() => {
    const j = this.journal();
    if (!j?.annee) {
      return '';
    }
    const page =
      this.pages() > 1 && j.lignes.length > 0
        ? `, page ${this.criteres().page} sur ${this.pages()}`
        : '';
    return `${j.total} action${j.total > 1 ? 's' : ''}${page}`;
  });

  ngOnInit(): void {
    this.route.queryParamMap
      .pipe(
        map((p) => JSON.stringify(criteresDe(p))),
        distinctUntilChanged(),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => this.charger());
    this.destroyRef.onDestroy(() => this.lectureEnCours?.unsubscribe());
  }

  /** L'année active n'est pas écrite dans l'adresse : un favori suit le changement d'année. */
  protected choisirAnnee(id: number | null): void {
    const active = this.annees().find((a) => a.etat === 'ACTIVE')?.id;
    this.aller({ annee: id === active ? null : id });
  }

  protected choisirAction(action: string | null): void {
    this.aller({ action });
  }

  protected effacer(): void {
    this.aller({ annee: null, action: null });
  }

  /** Changer un filtre revient à la première page. */
  private aller(changement: Params): void {
    void this.routeur.navigate([], {
      relativeTo: this.route,
      queryParams: { ...changement, page: null },
      queryParamsHandling: 'merge',
    });
  }

  /** La première page n'est pas écrite dans l'adresse. */
  protected versPage(page: number): Params {
    return { page: page === 1 ? null : page };
  }

  protected charger(): void {
    const criteres = this.criteres();
    this.lectureEnCours?.unsubscribe();
    this.chargement.set(true);
    this.erreur.set(null);
    this.journal.set(null);
    this.lectureEnCours = this.api.lire(criteres).subscribe({
      next: (j) => {
        this.chargement.set(false);
        this.annees.set(j.annees);
        this.journal.set(j);
        // Le lien de page activé a disparu : le focus passe au début de la nouvelle liste.
        if (this.pageLue !== null && this.pageLue !== criteres.page) {
          focaliserApresRendu(
            this.injector,
            () => this.hote.nativeElement.querySelector<HTMLElement>('#liste') ?? undefined,
          );
        }
        this.pageLue = criteres.page;
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
