import { Component, computed, input, output } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { Role } from '../core/auth/auth.service';
import { MENUS } from './menu';

/**
 * Barre latérale bleu marine (US-63) : le menu du rôle, groupé par rubrique. Repliée, elle ne
 * montre que les icônes, avec le libellé en info-bulle du navigateur (title) et comme nom accessible.
 */
@Component({
  selector: 'app-barre-laterale',
  imports: [RouterLink, RouterLinkActive, MatIconModule],
  templateUrl: './barre-laterale.html',
  styleUrl: './barre-laterale.scss',
  host: { '[class.reduite]': 'reduite()' },
})
export class BarreLaterale {
  readonly role = input.required<Role>();
  readonly reduite = input(false);
  /** Sur mobile, la barre est un tiroir : pas de bouton pour la réduire. */
  readonly mobile = input(false);

  readonly basculer = output<void>();
  readonly navigue = output<void>();

  protected readonly rubriques = computed(() => MENUS[this.role()]);
}
