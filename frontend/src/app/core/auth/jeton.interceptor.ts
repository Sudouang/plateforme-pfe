import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

/**
 * Ajoute le jeton JWT aux appels de l'API. Si l'API répond 401 (jeton expiré ou
 * compte désactivé), la session est fermée et l'utilisateur renvoyé à la connexion.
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
        void router.navigate(['/connexion'], { queryParams: { expiree: 1 } });
      }
      return throwError(() => erreur);
    }),
  );
};
