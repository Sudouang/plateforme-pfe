import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatToolbarModule } from '@angular/material/toolbar';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AnneeActive } from './core/annee/annee-active.service';
import { AuthService, LIBELLES_ROLES } from './core/auth/auth.service';
import { Cloche } from './notifications/cloche';

@Component({
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    MatToolbarModule,
    MatButtonModule,
    MatIconModule,
    Cloche,
  ],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App {
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);
  protected readonly libellesRoles = LIBELLES_ROLES;
  protected readonly annee = inject(AnneeActive).annee;

  constructor() {
    inject(AnneeActive).charger();
  }

  protected seDeconnecter(): void {
    this.auth.deconnexion();
    void this.router.navigate(['/connexion']);
  }
}
