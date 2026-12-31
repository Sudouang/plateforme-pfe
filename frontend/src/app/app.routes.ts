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
    path: 'mot-de-passe/oublie',
    loadComponent: () => import('./mot-de-passe/oublie').then((m) => m.MotDePasseOublie),
    canActivate: [nonConnecteGuard],
    title: 'Mot de passe oublié – Plateforme PFE',
  },
  {
    // Sans garde : le lien d'activation doit s'ouvrir même si une autre session est ouverte.
    path: 'mot-de-passe/nouveau',
    loadComponent: () => import('./mot-de-passe/nouveau').then((m) => m.NouveauMotDePasse),
    title: 'Choisir mon mot de passe – Plateforme PFE',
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
  {
    path: 'admin/annees',
    loadComponent: () => import('./admin/annees/annees').then((m) => m.Annees),
    canActivate: [roleGuard('ADMINISTRATEUR')],
    title: 'Années universitaires – Plateforme PFE',
  },
  {
    path: 'admin/salles',
    loadComponent: () => import('./admin/salles/salles').then((m) => m.Salles),
    canActivate: [roleGuard('ADMINISTRATEUR')],
    title: 'Salles – Plateforme PFE',
  },
  {
    path: 'admin/sujets-a-comparer',
    loadComponent: () =>
      import('./admin/sujets-a-comparer/sujets-a-comparer').then((m) => m.SujetsAComparer),
    canActivate: [roleGuard('ADMINISTRATEUR')],
    title: 'Sujets à comparer – Plateforme PFE',
  },
  {
    path: 'admin/journal',
    loadComponent: () => import('./admin/journal/journal').then((m) => m.PageDuJournal),
    canActivate: [roleGuard('ADMINISTRATEUR')],
    title: 'Journal – Plateforme PFE',
  },
  {
    path: 'soutenances/periodes',
    loadComponent: () => import('./soutenances/periodes').then((m) => m.Periodes),
    canActivate: [roleGuard('RESPONSABLE', 'ADMINISTRATEUR')],
    title: 'Période des soutenances – Plateforme PFE',
  },
  {
    path: 'soutenances/planning',
    loadComponent: () => import('./soutenances/planning').then((m) => m.Planning),
    canActivate: [roleGuard('RESPONSABLE', 'ADMINISTRATEUR')],
    title: 'Planning des soutenances – Plateforme PFE',
  },
  {
    path: 'evaluation/grille',
    loadComponent: () => import('./evaluation/grilles-evaluation').then((m) => m.GrillesEvaluation),
    canActivate: [roleGuard('RESPONSABLE', 'ADMINISTRATEUR')],
    title: "Grille d'évaluation – Plateforme PFE",
  },
  {
    path: 'evaluation/resultats',
    loadComponent: () => import('./evaluation/resultats').then((m) => m.PageResultats),
    canActivate: [roleGuard('RESPONSABLE', 'ADMINISTRATEUR')],
    title: 'Résultats – Plateforme PFE',
  },
  {
    path: 'soutenances/mes-soutenances',
    loadComponent: () => import('./soutenances/mes-soutenances').then((m) => m.MesSoutenances),
    canActivate: [roleGuard('ETUDIANT', 'ENSEIGNANT', 'RESPONSABLE', 'ENCADRANT_EXTERNE')],
    title: 'Mes soutenances – Plateforme PFE',
  },
  {
    path: 'soutenances/mes-soutenances/:soutenanceId/notes',
    loadComponent: () => import('./evaluation/mes-notes').then((m) => m.MesNotes),
    canActivate: [roleGuard('ENSEIGNANT', 'RESPONSABLE')],
    title: 'Mes notes – Plateforme PFE',
  },
  {
    path: 'soutenances/disponibilites',
    loadComponent: () => import('./soutenances/disponibilites').then((m) => m.Disponibilites),
    canActivate: [roleGuard('ENSEIGNANT', 'RESPONSABLE', 'ENCADRANT_EXTERNE')],
    title: 'Mes disponibilités – Plateforme PFE',
  },
  {
    path: 'sujets',
    loadComponent: () => import('./sujets/mes-sujets').then((m) => m.MesSujets),
    canActivate: [roleGuard('ENSEIGNANT', 'RESPONSABLE', 'ENCADRANT_EXTERNE')],
    title: 'Mes sujets – Plateforme PFE',
  },
  {
    path: 'sujets/nouveau',
    loadComponent: () => import('./sujets/proposer-sujet').then((m) => m.ProposerSujet),
    canActivate: [roleGuard('ENSEIGNANT', 'RESPONSABLE', 'ENCADRANT_EXTERNE')],
    title: 'Proposer un sujet – Plateforme PFE',
  },
  {
    path: 'catalogue',
    loadComponent: () => import('./sujets/catalogue').then((m) => m.Catalogue),
    canActivate: [roleGuard('ETUDIANT', 'ENSEIGNANT', 'RESPONSABLE', 'ADMINISTRATEUR')],
    title: 'Catalogue des sujets – Plateforme PFE',
  },
  {
    path: 'binome',
    loadComponent: () => import('./binome/binome').then((m) => m.Binome),
    canActivate: [roleGuard('ETUDIANT')],
    title: 'Mon binôme – Plateforme PFE',
  },
  {
    path: 'voeux',
    loadComponent: () => import('./voeux/voeux').then((m) => m.Voeux),
    canActivate: [roleGuard('ETUDIANT')],
    title: 'Mes vœux – Plateforme PFE',
  },
  {
    path: 'calendrier-voeux',
    loadComponent: () => import('./voeux/calendrier-voeux').then((m) => m.CalendrierVoeux),
    canActivate: [roleGuard('RESPONSABLE', 'ADMINISTRATEUR')],
    title: 'Vœux par filière – Plateforme PFE',
  },
  {
    path: 'affectation',
    loadComponent: () => import('./affectation/affectation').then((m) => m.Affectation),
    canActivate: [roleGuard('RESPONSABLE', 'ADMINISTRATEUR')],
    title: 'Affectation des sujets – Plateforme PFE',
  },
  {
    path: 'projets-repris',
    loadComponent: () => import('./reprises/reprises').then((m) => m.Reprises),
    canActivate: [roleGuard('RESPONSABLE', 'ADMINISTRATEUR')],
    title: 'Projets repris – Plateforme PFE',
  },
  {
    path: 'regles-binome',
    loadComponent: () => import('./binome/regles-binome').then((m) => m.ReglesBinome),
    canActivate: [roleGuard('RESPONSABLE', 'ADMINISTRATEUR')],
    title: 'Binômes par filière – Plateforme PFE',
  },
  {
    path: 'jalons',
    loadComponent: () => import('./jalons/mes-jalons').then((m) => m.MesJalons),
    canActivate: [roleGuard('ETUDIANT', 'ENSEIGNANT', 'RESPONSABLE', 'ENCADRANT_EXTERNE')],
    title: 'Jalons – Plateforme PFE',
  },
  {
    path: 'reunions',
    loadComponent: () => import('./reunions/reunions').then((m) => m.Reunions),
    canActivate: [roleGuard('ETUDIANT', 'ENSEIGNANT', 'RESPONSABLE', 'ENCADRANT_EXTERNE')],
    title: 'Réunions – Plateforme PFE',
  },
  {
    path: 'jalons/filieres',
    loadComponent: () => import('./jalons/jalons-filieres').then((m) => m.JalonsFilieres),
    canActivate: [roleGuard('RESPONSABLE', 'ADMINISTRATEUR')],
    title: 'Jalons par filière – Plateforme PFE',
  },
  {
    path: 'profil',
    loadComponent: () => import('./profil/profil').then((m) => m.Profil),
    canActivate: [connecteGuard],
    title: 'Mon profil – Plateforme PFE',
  },
  {
    path: 'notifications',
    loadComponent: () => import('./notifications/notifications').then((m) => m.Notifications),
    canActivate: [connecteGuard],
    title: 'Notifications – Plateforme PFE',
  },
  {
    path: 'avancement',
    loadComponent: () => import('./avancement/avancement').then((m) => m.Avancement),
    canActivate: [roleGuard('RESPONSABLE', 'ADMINISTRATEUR')],
    title: 'Avancement – Plateforme PFE',
  },
  {
    path: 'statistiques',
    loadComponent: () => import('./statistiques/statistiques').then((m) => m.Statistiques),
    canActivate: [roleGuard('RESPONSABLE', 'ADMINISTRATEUR')],
    title: 'Statistiques – Plateforme PFE',
  },
  {
    path: 'sujets/a-valider',
    loadComponent: () => import('./sujets/sujets-a-valider').then((m) => m.SujetsAValider),
    canActivate: [roleGuard('RESPONSABLE')],
    title: 'Sujets à valider – Plateforme PFE',
  },
  {
    path: 'sujets/:id/modifier',
    loadComponent: () => import('./sujets/proposer-sujet').then((m) => m.ProposerSujet),
    canActivate: [roleGuard('ENSEIGNANT', 'RESPONSABLE', 'ENCADRANT_EXTERNE')],
    title: 'Modifier un sujet – Plateforme PFE',
  },
  {
    path: 'sujets/:id',
    loadComponent: () => import('./sujets/fiche-sujet').then((m) => m.FicheSujet),
    canActivate: [connecteGuard],
    title: 'Sujet – Plateforme PFE',
  },
  { path: '**', redirectTo: '' },
];
