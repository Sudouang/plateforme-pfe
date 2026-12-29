import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, inject, input, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatSidenavModule } from '@angular/material/sidenav';
import { RouterOutlet } from '@angular/router';
import { map } from 'rxjs';
import { Role } from '../core/auth/auth.service';
import { BarreLaterale } from './barre-laterale';
import { BarreSuperieure } from './barre-superieure';
import { enregistrerMenuReduit, lireMenuReduit } from './menu-reduit';

/** En dessous de cette largeur, la barre latérale devient un tiroir (même seuil dans cadre.scss). */
export const ECRAN_ETROIT = '(max-width: 959.98px)';

/**
 * Coquille d'un utilisateur connecté : le menu, la barre du haut et la page. Elle est chargée à part
 * (@defer dans app.html), car la page de connexion n'en a pas besoin.
 */
@Component({
  selector: 'app-coquille',
  imports: [RouterOutlet, MatSidenavModule, BarreLaterale, BarreSuperieure],
  templateUrl: './coquille.html',
  styleUrl: './coquille.scss',
})
export class Coquille {
  readonly role = input.required<Role>();

  protected readonly mobile = toSignal(
    inject(BreakpointObserver)
      .observe(ECRAN_ETROIT)
      .pipe(map((etat) => etat.matches)),
    { initialValue: false },
  );
  protected readonly reduite = signal(lireMenuReduit());
  protected readonly tiroirOuvert = signal(false);

  protected basculer(): void {
    this.reduite.update((r) => !r);
    enregistrerMenuReduit(this.reduite());
  }

  /** Sur mobile, le tiroir se referme dès qu'on a choisi une page. */
  protected apresNavigation(): void {
    if (this.mobile()) {
      this.tiroirOuvert.set(false);
    }
  }
}
