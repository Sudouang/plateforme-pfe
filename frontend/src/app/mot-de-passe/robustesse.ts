import {
  AbstractControl,
  FormGroupDirective,
  NgForm,
  ValidationErrors,
  ValidatorFn,
} from '@angular/forms';
import { ErrorStateMatcher } from '@angular/material/core';

/** Même règle que le serveur : 10 à 72 caractères, au moins une lettre et un chiffre. */
export const robustesse: ValidatorFn = (c: AbstractControl): ValidationErrors | null => {
  const v = String(c.value ?? '');
  if (!v) {
    return null; // laissé à Validators.required
  }
  if (v.length < 10) {
    return { tropCourt: true };
  }
  if (v.length > 72) {
    return { tropLong: true };
  }
  if (!/\p{L}/u.test(v) || !/\d/.test(v)) {
    return { lettreEtChiffre: true };
  }
  return null;
};

/** Erreur posée sur le groupe quand les deux saisies diffèrent. */
export const confirmationIdentique: ValidatorFn = (g: AbstractControl): ValidationErrors | null => {
  const mdp = g.get('motDePasse')?.value;
  const conf = g.get('confirmation')?.value;
  return conf && mdp !== conf ? { differents: true } : null;
};

/**
 * Affiche l'erreur « deux saisies différentes » sous le champ Confirmation (US-65). Material
 * réévalue cet état à chaque vérification : il suit donc aussi les modifications du premier champ.
 * Comme pour les autres erreurs, il n'apparaît qu'une fois le champ quitté ou le formulaire soumis.
 */
export class ConfirmationEnErreur implements ErrorStateMatcher {
  isErrorState(control: AbstractControl | null, form: FormGroupDirective | NgForm | null): boolean {
    const enErreur = !!control?.invalid || !!control?.parent?.hasError('differents');
    return enErreur && (!!control?.touched || !!form?.submitted);
  }
}
