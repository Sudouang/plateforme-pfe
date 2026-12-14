import { Routes } from '@angular/router';
import { Accueil } from './accueil/accueil';
import { Connexion } from './connexion/connexion';
import { connecteGuard, nonConnecteGuard } from './core/auth/guards';

export const routes: Routes = [
  {
    path: 'connexion',
    component: Connexion,
    canActivate: [nonConnecteGuard],
    title: 'Connexion – Plateforme PFE',
  },
  { path: '', component: Accueil, canActivate: [connecteGuard], title: 'Accueil – Plateforme PFE' },
  { path: '**', redirectTo: '' },
];
