import { afterNextRender, Injector } from '@angular/core';
import { AbstractControl } from '@angular/forms';

/**
 * Donne le focus au premier champ invalide d'un formulaire (US-65), pour qu'un utilisateur au
 * clavier arrive directement sur l'erreur à corriger après une validation refusée. L'état vient
 * des contrôles du groupe, pas des classes CSS, qui ne sont mises à jour qu'au rendu suivant.
 * Renvoie le champ focalisé, ou null s'il n'y en a pas.
 */
export function focaliserPremiereErreur(
  formulaire: HTMLElement,
  groupe: AbstractControl,
): HTMLElement | null {
  const champs = formulaire.querySelectorAll<HTMLElement>('[formControlName]');
  const champ =
    Array.from(champs).find((c) => groupe.get(c.getAttribute('formControlName')!)?.invalid) ?? null;
  champ?.focus();
  return champ;
}

/**
 * Donne le focus à un élément après le prochain rendu (US-65) : utile pour un message qui vient
 * d'apparaître, comme une erreur renvoyée par le serveur (l'élément doit porter tabindex="-1").
 */
export function focaliserApresRendu(injector: Injector, element: () => HTMLElement | undefined) {
  afterNextRender(() => element()?.focus(), { injector });
}
