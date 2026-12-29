import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { Constat } from './annees.api';

/** Points à finir dans une année, avec leur conseil et le nom de chaque élément (US-54). */
@Component({
  selector: 'app-constats',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @for (c of constats(); track c.titre) {
      <section>
        <h4>{{ c.titre }}</h4>
        <p>{{ c.conseil }}</p>
        <ul>
          @for (e of c.elements; track $index) {
            <li>{{ e }}</li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    section {
      margin-top: 8px;
    }

    h4,
    p {
      margin: 0;
      font-size: 14px;
    }

    ul {
      margin: 4px 0 0;
      padding-left: 20px;
      overflow-wrap: anywhere;
    }
  `,
})
export class Constats {
  readonly constats = input.required<Constat[]>();
}
