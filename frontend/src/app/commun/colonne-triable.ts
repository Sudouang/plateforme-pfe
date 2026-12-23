import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

export type SensTri = 'asc' | 'desc';

/** Le tri d'un tableau : la colonne et le sens. */
export interface Tri<C extends string = string> {
  colonne: C;
  sens: SensTri;
}

/**
 * En-tête de colonne triable (US-69). Le texte de l'en-tête devient un bouton : un clic trie sur
 * cette colonne, un second clic inverse le sens. `aria-sort` annonce le tri en cours aux lecteurs
 * d'écran ; une flèche le montre à l'œil, en plus de l'annonce, jamais à sa place.
 *
 *   <th appColonneTriable="nom" [tri]="tri()" (triChange)="tri.set($event)">Nom</th>
 *
 * Une entrée et une sortie plutôt qu'un `model()` : la liaison à double sens ajouterait ses
 * instructions au bundle initial.
 */
@Component({
  selector: 'th[appColonneTriable]',
  imports: [MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { scope: 'col', class: 'colonne-triable', '[attr.aria-sort]': 'ariaSort()' },
  template: `
    <button type="button" class="tri" (click)="basculer()">
      <ng-content />
      @if (active()) {
        <mat-icon aria-hidden="true">{{ fleche().icone }}</mat-icon>
      }
    </button>
  `,
  styles: `
    .tri {
      display: inline-flex;
      align-items: center;
      gap: 4px;
      padding: 0;
      border: 0;
      background: none;
      font: inherit;
      color: inherit;
      cursor: pointer;
    }

    .tri:hover {
      text-decoration: underline;
    }

    .tri:focus-visible {
      outline: 2px solid var(--pfe-accent);
      outline-offset: 2px;
      border-radius: var(--pfe-rayon-petit);
    }

    mat-icon {
      width: 16px;
      height: 16px;
      font-size: 16px;
    }

    :host([aria-sort]) .tri {
      color: var(--pfe-texte);
      font-weight: 600;
    }
  `,
})
export class ColonneTriable {
  readonly appColonneTriable = input.required<string>();
  readonly tri = input.required<Tri>();
  readonly triChange = output<Tri>();

  protected readonly active = computed(() => this.tri().colonne === this.appColonneTriable());
  protected readonly fleche = computed(() => FLECHES[this.tri().sens]);
  protected readonly ariaSort = computed(() =>
    this.active() ? (this.tri().sens === 'asc' ? 'ascending' : 'descending') : null,
  );

  protected basculer(): void {
    const colonne = this.appColonneTriable();
    const t = this.tri();
    this.triChange.emit(
      t.colonne === colonne
        ? { colonne, sens: t.sens === 'asc' ? 'desc' : 'asc' }
        : { colonne, sens: 'asc' },
    );
  }
}

// Écrit sous la forme d'entrées « icone » pour que scripts/icones.mjs ajoute les icônes à la police.
const FLECHES: Record<SensTri, { icone: string }> = {
  asc: { icone: 'arrow_upward' },
  desc: { icone: 'arrow_downward' },
};

const COLLATION = new Intl.Collator('fr', { sensitivity: 'base', numeric: true });

/**
 * Trie une liste déjà chargée (tableaux courts de l'administration) : textes comparés selon
 * l'ordre français, sans tenir compte de la casse ni des accents ; l'identifiant départage les
 * égalités, pour un ordre stable.
 */
export function trierListe<T extends { id: number }, C extends string>(
  liste: readonly T[],
  tri: Tri<C>,
  valeurs: Record<C, (t: T) => string | number | boolean | null>,
): T[] {
  const valeur = valeurs[tri.colonne];
  const signe = tri.sens === 'asc' ? 1 : -1;
  return [...liste].sort((a, b) => {
    const [x, y] = [valeur(a), valeur(b)];
    const ordre =
      typeof x === 'string' || typeof y === 'string'
        ? COLLATION.compare(String(x ?? ''), String(y ?? ''))
        : Number(x ?? 0) - Number(y ?? 0);
    return ordre * signe || a.id - b.id;
  });
}
