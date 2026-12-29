import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { AnneeActive } from './core/annee/annee-active.service';
import { AuthService } from './core/auth/auth.service';
import { Cadre } from './navigation/cadre';
import { Coquille } from './navigation/coquille';
import { EchecChargement } from './navigation/echec-chargement';

@Component({
  imports: [RouterOutlet, Cadre, Coquille, EchecChargement],
  selector: 'app-root',
  templateUrl: './app.html',
})
export class App {
  protected readonly auth = inject(AuthService);

  constructor() {
    inject(AnneeActive).charger();
  }
}
