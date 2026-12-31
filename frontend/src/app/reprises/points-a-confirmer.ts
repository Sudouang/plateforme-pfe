import { ChangeDetectionStrategy, Component, computed, input, linkedSignal } from '@angular/core';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
import { ConfirmationReprise } from './reprises.api';

/**
 * L'effet sur le planning et ce que le responsable doit confirmer (US-80). La confirmation ne vaut que pour
 * les points affichés : `confirme` redevient faux dès qu'ils changent.
 */
@Component({
  selector: 'app-points-a-confirmer',
  imports: [MatCheckboxModule, MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (planning(); as effet) {
      <p class="information">
        <mat-icon aria-hidden="true">calendar_month</mat-icon>
        <span>{{ effet }}</span>
      </p>
    }
    @if (points().length > 0) {
      <div class="attention">
        <mat-icon aria-hidden="true">warning</mat-icon>
        <div>
          <strong>À confirmer</strong>
          <ul>
            @for (c of points(); track c.code) {
              <li>{{ c.texte }}</li>
            }
          </ul>
        </div>
      </div>
      <mat-checkbox [checked]="confirme()" (change)="confirmer($event.checked)"
        >J'ai lu ces points et je les confirme</mat-checkbox
      >
    }
  `,
  styleUrl: './points-a-confirmer.scss',
})
export class PointsAConfirmer {
  readonly planning = input<string | null>(null);
  readonly points = input.required<ConfirmationReprise[]>();
  /** À changer pour redemander la confirmation, même si les points sont restés les mêmes. */
  readonly lecture = input(0);

  private readonly cle = computed(() =>
    this.points()
      .map((c) => c.code)
      .join('|'),
  );
  /** Les codes confirmés, tels qu'ils étaient affichés. */
  private readonly confirmes = linkedSignal<number, string | null>({
    source: this.lecture,
    computation: () => null,
  });
  readonly confirme = computed(() => this.points().length === 0 || this.confirmes() === this.cle());

  protected confirmer(coche: boolean): void {
    this.confirmes.set(coche ? this.cle() : null);
  }
}
