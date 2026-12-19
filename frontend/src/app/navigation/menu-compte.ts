import { Component, computed, inject } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { Router, RouterLink } from '@angular/router';
import { AuthService, LIBELLES_ROLES } from '../core/auth/auth.service';
import { initialesDe } from './menu';

/**
 * Menu du compte (US-63) : avatar, nom et rôle ; « Mon profil » et « Se déconnecter ».
 * Chargé après l'affichage (@defer), comme la cloche, pour alléger le bundle initial.
 */
@Component({
  selector: 'app-menu-compte',
  imports: [RouterLink, MatIconModule, MatMenuModule],
  templateUrl: './menu-compte.html',
  styleUrl: './menu-compte.scss',
})
export class MenuCompte {
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);
  protected readonly libellesRoles = LIBELLES_ROLES;

  protected readonly initiales = computed(() => initialesDe(this.auth.utilisateur()));

  protected seDeconnecter(): void {
    this.auth.deconnexion();
    void this.router.navigate(['/connexion']);
  }
}
