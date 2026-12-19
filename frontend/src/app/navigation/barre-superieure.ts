import { Component, computed, inject, input, output } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { ActivatedRouteSnapshot, NavigationEnd, Router, RouterLink } from '@angular/router';
import { filter, map, startWith } from 'rxjs';
import { AnneeActive } from '../core/annee/annee-active.service';
import { AuthService } from '../core/auth/auth.service';
import { Cloche } from '../notifications/cloche';
import { initialesDe, trouverDansMenu } from './menu';
import { MenuCompte } from './menu-compte';

/** Un élément du fil d'Ariane : un lien, sauf la rubrique et la page affichée. */
export interface Miette {
  libelle: string;
  lien?: string;
}

const SUFFIXE_TITRE = ' – Plateforme PFE';

/**
 * Barre du haut (US-63) : fil d'Ariane, année universitaire, notifications et menu du compte
 * (ces deux derniers chargés après l'affichage).
 * Sur mobile, un bouton ouvre la barre latérale.
 */
@Component({
  selector: 'app-barre-superieure',
  imports: [RouterLink, MatButtonModule, MatIconModule, Cloche, MenuCompte],
  templateUrl: './barre-superieure.html',
  styleUrl: './barre-superieure.scss',
})
export class BarreSuperieure {
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);
  protected readonly annee = inject(AnneeActive).annee;

  readonly mobile = input(false);
  readonly ouvrirMenu = output<void>();

  private readonly page = toSignal(
    this.router.events.pipe(
      filter((e) => e instanceof NavigationEnd),
      startWith(null),
      map(() => ({
        url: this.router.url,
        titre: titreDeLaPage(this.router.routerState.snapshot.root),
      })),
    ),
    { initialValue: { url: '/', titre: '' } },
  );

  protected readonly fil = computed<Miette[]>(() => {
    const utilisateur = this.auth.utilisateur();
    const { url, titre } = this.page();
    const trouve = utilisateur ? trouverDansMenu(utilisateur.role, url) : null;
    if (!trouve) {
      return titre ? [{ libelle: titre }] : [];
    }
    const miettes: Miette[] = [
      { libelle: trouve.rubrique.titre },
      { libelle: trouve.entree.libelle, lien: trouve.entree.lien },
    ];
    // Sous-page d'une entrée (fiche, formulaire) : son titre s'ajoute au bout du fil.
    if (url.split(/[?#]/)[0] !== trouve.entree.lien && titre && titre !== trouve.entree.libelle) {
      miettes.push({ libelle: titre });
    }
    return miettes;
  });

  protected readonly initiales = computed(() => initialesDe(this.auth.utilisateur()));
}

/** Le titre de la route affichée, sans le suffixe commun à toutes les pages. */
function titreDeLaPage(racine: ActivatedRouteSnapshot): string {
  let route = racine;
  while (route.firstChild) {
    route = route.firstChild;
  }
  const titre = typeof route.title === 'string' ? route.title : '';
  return titre.endsWith(SUFFIXE_TITRE) ? titre.slice(0, -SUFFIXE_TITRE.length) : titre;
}
