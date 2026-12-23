import { Injectable, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { Observable, catchError, defer, finalize, from, map, of, switchMap } from 'rxjs';

/** Ce que le dialogue de confirmation affiche. */
export interface DemandeConfirmation {
  /** Titre court du dialogue, par exemple « Publier l'affectation ». */
  titre: string;
  /** Le message complet : ce qui va se passer et ce qui sera perdu. */
  message: string;
  /** Libellé du bouton qui confirme : un verbe qui dit ce qu'il fait (« Supprimer »). */
  action: string;
  /** Action irréversible ou destructrice : le bouton prend le style « danger ». */
  danger?: boolean;
}

/**
 * Confirmation avant une action importante (US-69), à la place de `window.confirm()` : un dialogue
 * Material accessible, chargé à la demande pour ne pas alourdir le bundle initial.
 *
 * Contrairement à `confirm()`, le dialogue ne bloque pas la page : tant qu'une confirmation est
 * ouverte (ou en cours de chargement), toute autre demande répond aussitôt « non ». Un double clic
 * sur un bouton n'ouvre donc qu'un dialogue et ne lance l'action qu'une fois.
 *
 *   this.confirmation
 *     .demander({ titre: 'Supprimer le compte rendu', message, action: 'Supprimer', danger: true })
 *     .subscribe((oui) => { if (oui) { … } });
 */
@Injectable({ providedIn: 'root' })
export class Confirmation {
  private readonly dialogue = inject(MatDialog);
  private ouverte = false;

  demander(demande: DemandeConfirmation): Observable<boolean> {
    return defer(() => {
      if (this.ouverte) {
        return of(false);
      }
      this.ouverte = true;
      return from(import('./confirmation-dialog')).pipe(
        switchMap(({ ConfirmationDialog }) =>
          this.dialogue
            .open<unknown, DemandeConfirmation, boolean>(ConfirmationDialog, {
              data: demande,
              role: 'alertdialog',
              autoFocus: '.annuler',
              width: 'min(480px, calc(100vw - 32px))',
            })
            .afterClosed(),
        ),
        // Libéré avant de répondre : une seconde confirmation peut s'enchaîner sur la première.
        map((reponse) => {
          this.ouverte = false;
          return reponse === true;
        }),
        catchError(() => of(false)),
        finalize(() => (this.ouverte = false)),
      );
    });
  }
}
