import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { Chargement } from '../commun/chargement';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { Comparaison, SujetsApi } from './sujets.api';
import { SujetsProches } from './sujets-proches';

/**
 * « Sujets à comparer » (US-57), au-dessus de la décision du responsable. C'est une aide, chargée à
 * part : elle ne bloque jamais la décision, même si le calcul échoue.
 */
@Component({
  selector: 'app-comparaison-sujet',
  imports: [MatButtonModule, Chargement, EnTeteCarte, SujetsProches],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section aria-labelledby="titre-comparaison">
      <app-en-tete-carte titre="Sujets à comparer" idTitre="titre-comparaison" icone="search" />
      <div class="corps">
        @if (echec()) {
          <p role="status">
            La comparaison avec les autres sujets n'a pas pu être faite. Vous pouvez quand même
            valider ou refuser ce sujet.
            <button mat-button type="button" (click)="reessayer()">Réessayer</button>
          </p>
        } @else if (comparaison(); as c) {
          @if (total()) {
            <p>
              Ces sujets ont des mots en commun avec celui-ci. Ouvrez-les pour comparer : la
              décision vous revient.
            </p>
            <app-sujets-proches [comparaison]="c" />
          } @else {
            <p>
              Aucun sujet proche trouvé par les mots. Cela ne prouve pas que le sujet est nouveau.
            </p>
          }
        } @else {
          <app-chargement libelle="Recherche de sujets à comparer…" compact />
        }
      </div>
    </section>
  `,
  styleUrl: './comparaison-sujet.scss',
})
export class ComparaisonSujet {
  private readonly api = inject(SujetsApi);

  readonly sujetId = input.required<number>();
  protected readonly comparaison = signal<Comparaison | null>(null);
  protected readonly echec = signal(false);
  private readonly essai = signal(0);

  protected readonly total = computed(() => {
    const c = this.comparaison();
    return c ? c.passes.total + c.annee.total : 0;
  });

  constructor() {
    effect((nettoyer) => {
      this.essai();
      this.comparaison.set(null);
      this.echec.set(false);
      const lecture = this.api.proches(this.sujetId()).subscribe({
        next: (c) => this.comparaison.set(c),
        error: () => this.echec.set(true),
      });
      nettoyer(() => lecture.unsubscribe());
    });
  }

  protected reessayer(): void {
    this.essai.update((n) => n + 1);
  }
}
