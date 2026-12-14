import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService, Role } from './auth.service';

/** Page réservée aux utilisateurs connectés. */
export const connecteGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  if (auth.jeton()) {
    return true;
  }
  return inject(Router).createUrlTree(['/connexion'], { queryParams: { retour: state.url } });
};

/** Page réservée à certains rôles ; les autres sont renvoyés à l'accueil. */
export function roleGuard(...roles: Role[]): CanActivateFn {
  return (route, state) => {
    const resultat = connecteGuard(route, state);
    if (resultat !== true) {
      return resultat;
    }
    return inject(AuthService).aLeRole(...roles) ? true : inject(Router).createUrlTree(['/']);
  };
}

/** La page de connexion n'a plus d'intérêt une fois connecté. */
export const nonConnecteGuard: CanActivateFn = () =>
  inject(AuthService).jeton() ? inject(Router).createUrlTree(['/']) : true;
