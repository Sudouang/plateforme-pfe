import { DatePipe, DecimalPipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  inject,
  Injector,
  input,
  OnInit,
  signal,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { messageErreurApi } from '../admin/messages';
import { focaliserApresRendu } from '../commun/focus';
import { MesResultatsApi, ResultatEtudiant } from './mes-resultats.api';

/**
 * « Mon résultat » (US-53, H-43), dans la carte d'une soutenance : la note finale, puis le poids et la
 * moyenne du jury pour chaque critère. Rien ne s'affiche avant la publication, pas même un chargement.
 * Une erreur reste dans ce bloc : la date, la salle et le jury ne dépendent pas de cet appel.
 */
@Component({
  selector: 'app-mon-resultat',
  imports: [DatePipe, DecimalPipe, MatButtonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  // Reçoit le focus si le bouton « Réessayer » disparaît sans qu'un résultat le remplace.
  host: { tabindex: '-1' },
  templateUrl: './mon-resultat.html',
  styleUrl: './mon-resultat.scss',
})
export class MonResultat implements OnInit {
  private readonly api = inject(MesResultatsApi);
  private readonly injector = inject(Injector);
  private readonly hote = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly titre = viewChild<ElementRef<HTMLElement>>('titre');

  readonly soutenanceId = input.required<number>();
  /** Niveau du titre pour un lecteur d'écran, si la carte n'est pas sous un titre de niveau 2. */
  readonly niveau = input<number | null>(null);

  protected readonly resultat = signal<ResultatEtudiant | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);

  ngOnInit(): void {
    this.charger();
  }

  protected reessayer(): void {
    this.charger(() =>
      focaliserApresRendu(
        this.injector,
        () => this.titre()?.nativeElement ?? this.hote.nativeElement,
      ),
    );
  }

  private charger(ensuite?: () => void): void {
    this.enCours.set(true);
    this.api.mes().subscribe({
      next: (liste) => {
        this.enCours.set(false);
        this.erreur.set(null);
        this.resultat.set(liste.find((r) => r.soutenanceId === this.soutenanceId()) ?? null);
        ensuite?.();
      },
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
