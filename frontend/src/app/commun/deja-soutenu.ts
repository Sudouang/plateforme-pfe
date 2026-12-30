import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { EnTeteCarte } from './en-tete-carte';

/** US-80 : l'étudiant a soutenu une année passée ; il n'a ni binôme, ni vœux cette année. */
@Component({
  selector: 'app-deja-soutenu',
  imports: [MatButtonModule, RouterLink, EnTeteCarte],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="bloc" aria-labelledby="titre-deja-soutenu">
      <app-en-tete-carte
        titre="Vous avez déjà soutenu"
        idTitre="titre-deja-soutenu"
        icone="fact_check"
      />
      <p>
        Vous avez soutenu votre projet en {{ annee() }} : vous n'avez rien à faire cette année. Pour
        refaire un PFE, demandez au responsable de votre filière de vous réinscrire.
      </p>
      <a mat-button routerLink="/soutenances/mes-soutenances">Voir mon résultat</a>
    </section>
  `,
  styleUrl: '../admin/structure/structure.scss',
})
export class DejaSoutenu {
  readonly annee = input.required<string>();
}
