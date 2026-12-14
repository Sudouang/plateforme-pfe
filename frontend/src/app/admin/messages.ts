import { HttpErrorResponse } from '@angular/common/http';

/** Message lisible à partir d'une erreur de l'API (champ « detail » du ProblemDetail). */
export function messageErreurApi(e: unknown): string {
  if (e instanceof HttpErrorResponse) {
    const detail = (e.error as { detail?: string } | null)?.detail;
    if (e.status === 400 && (!detail || detail === 'Invalid request content.')) {
      return 'Certains champs sont invalides.';
    }
    if (detail) {
      return detail;
    }
    if (e.status === 0) {
      return 'Le serveur ne répond pas.';
    }
  }
  return "L'opération a échoué.";
}
