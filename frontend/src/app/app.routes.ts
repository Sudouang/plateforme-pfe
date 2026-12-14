import { Routes } from '@angular/router';
import { connecteGuard, nonConnecteGuard, roleGuard } from './core/auth/guards';

// Chaque écran est chargé à la demande : le bundle initial reste léger.
export const routes: Routes = [
  {
    path: 'connexion',
    loadComponent: () => import('./connexion/connexion').then((m) => m.Connexion),
    canActivate: [nonConnecteGuard],
    title: 'Connexion – Plateforme PFE',
  },
  {
    path: '',
    loadComponent: () => import('./accueil/accueil').then((m) => m.Accueil),
    canActivate: [connecteGuard],
    title: 'Accueil – Plateforme PFE',
  },
  {
    path: 'admin/structure',
    loadComponent: () => import('./admin/structure/structure').then((m) => m.Structure),
    canActivate: [roleGuard('ADMINISTRATEUR')],
    title: 'Départements et filières – Plateforme PFE',
  },
  {
    path: 'admin/comptes',
    loadComponent: () => import('./admin/comptes/comptes').then((m) => m.Comptes),
    canActivate: [roleGuard('ADMINISTRATEUR')],
    title: 'Comptes utilisateurs – Plateforme PFE',
  },
  { path: '**', redirectTo: '' },
];
