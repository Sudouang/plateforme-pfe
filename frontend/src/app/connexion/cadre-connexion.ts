import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/**
 * Cadre des pages publiques (US-65) : connexion, mot de passe oublié et choix du mot de passe.
 * À gauche, le panneau bleu marine de la charte (marque, présentation, année universitaire) ;
 * à droite, la carte du formulaire, projetée. Sous 720 px, le panneau devient un bandeau.
 *
 * Le titre de la page (h1) appartient au formulaire projeté : le panneau n'a pas de titre, pour
 * qu'un lecteur d'écran arrive directement sur ce que la page demande.
 */
@Component({
  selector: 'app-cadre-connexion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './cadre-connexion.html',
  styleUrl: './cadre-connexion.scss',
})
export class CadreConnexion {
  /** Libellé de l'année universitaire active, s'il est connu (affiché par la connexion). */
  readonly annee = input<string | null>(null);
}
