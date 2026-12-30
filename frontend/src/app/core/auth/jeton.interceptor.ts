import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

/**
 * Ajoute le jeton JWT aux appels de l'API. Si l'API répond 401 (jeton expiré ou
 * compte désactivé), la session est fermée et l'utilisateur renvoyé à la connexion, qui le
 * ramènera ensuite à la page quittée.
 */
export const jetonInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith('/api/') || req.url === '/api/auth/connexion') {
    return next(req);
  }
  const auth = inject(AuthService);
  const router = inject(Router);
  const jeton = auth.jeton();
  const requete = jeton ? req.clone({ setHeaders: { Authorization: `Bearer ${jeton}` } }) : req;
  return next(requete).pipe(
    catchError((erreur: unknown) => {
      if (erreur instanceof HttpErrorResponse && erreur.status === 401) {
        auth.deconnexion();
        allerALaConnexion(router);
      }
      return throwError(() => erreur);
    }),
  );
};

function allerALaConnexion(router: Router): void {
  // La page en cours d'ouverture, sinon la page affichée, avec ses filtres.
  const page = router.currentNavigation()?.extractedUrl.toString() ?? router.url;
  // Une page fait plusieurs appels : seul le premier refus compte, il a déjà retenu la page.
  if (page.split('?')[0] === '/connexion') {
    return;
  }
  const retour = page === '/' ? {} : { retour: page };
  void router.navigate(['/connexion'], { queryParams: { expiree: 1, ...retour } });
}
