import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatSidenavModule } from '@angular/material/sidenav';
import { RouterOutlet } from '@angular/router';
import { map } from 'rxjs';
import { AnneeActive } from './core/annee/annee-active.service';
import { AuthService } from './core/auth/auth.service';
import { BarreLaterale } from './navigation/barre-laterale';
import { BarreSuperieure } from './navigation/barre-superieure';

/** Mémorise, dans le navigateur, le choix « menu réduit ». */
export const CLE_MENU_REDUIT = 'pfe.menu-reduit';
/** En dessous de cette largeur, la barre latérale devient un tiroir. */
export const ECRAN_ETROIT = '(max-width: 959.98px)';

@Component({
  imports: [RouterOutlet, MatSidenavModule, BarreLaterale, BarreSuperieure],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App {
  protected readonly auth = inject(AuthService);

  protected readonly mobile = toSignal(
    inject(BreakpointObserver)
      .observe(ECRAN_ETROIT)
      .pipe(map((etat) => etat.matches)),
    { initialValue: false },
  );
  protected readonly reduite = signal(localStorage.getItem(CLE_MENU_REDUIT) === 'oui');
  protected readonly tiroirOuvert = signal(false);

  constructor() {
    inject(AnneeActive).charger();
  }

  protected basculer(): void {
    const reduite = !this.reduite();
    this.reduite.set(reduite);
    localStorage.setItem(CLE_MENU_REDUIT, reduite ? 'oui' : 'non');
  }

  /** Sur mobile, le tiroir se referme dès qu'on a choisi une page. */
  protected apresNavigation(): void {
    if (this.mobile()) {
      this.tiroirOuvert.set(false);
    }
  }
}
