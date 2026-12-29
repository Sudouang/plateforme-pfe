import { AbstractControl, ValidationErrors } from '@angular/forms';

/** Bornes d'un motif interne, les mêmes que celles du serveur (H-28). */
export const MOTIF_MIN = 10;
export const MOTIF_MAX = 500;

/** Le motif compte de 10 à 500 caractères, espaces du début et de la fin non comptés. */
export function longueurMotif(c: AbstractControl<string>): ValidationErrors | null {
  const n = (c.value ?? '').trim().length;
  return n < MOTIF_MIN ? { court: n } : n > MOTIF_MAX ? { long: n } : null;
}
