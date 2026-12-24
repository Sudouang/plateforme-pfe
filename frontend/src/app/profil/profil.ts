import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxChange, MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
import { messageErreurApi } from '../admin/messages';
import { LIBELLES_ROLES } from '../core/auth/auth.service';
import { Profil as Vue, ProfilApi } from './profil.api';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { MesSpecialites } from './mes-specialites';

/** Avis qui partent toujours par e-mail, quelle que soit la préférence. */
export const AVIS_IMPORTANTS = [
  'Décision sur un sujet proposé (validé ou refusé)',
  'Relecture d’un livrable (validé ou à revoir, avec le commentaire)',
  'Rappel trois jours avant la date limite d’un jalon sans dépôt',
  'Convocation à la soutenance',
];

/**
 * « Mon profil » (US-33) : l'utilisateur choisit s'il reçoit aussi par e-mail les avis
 * secondaires (binôme, vœux, affectation, jalons, dépôts, réunions). Ils restent de toute façon
 * dans ses notifications ; les avis importants partent toujours par e-mail. Un enseignant ou un
 * responsable y saisit aussi ses spécialités (US-74).
 */
@Component({
  selector: 'app-profil',
  imports: [MatButtonModule, MatCheckboxModule, MatIconModule, EnTeteCarte, MesSpecialites],
  templateUrl: './profil.html',
  styleUrls: ['../admin/structure/structure.scss', './profil.scss'],
})
export class Profil implements OnInit {
  private readonly api = inject(ProfilApi);

  protected readonly vue = signal<Vue | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enregistre = signal(false);
  protected readonly envoi = signal(false);
  protected readonly libellesRoles = LIBELLES_ROLES;
  protected readonly importants = AVIS_IMPORTANTS;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.profil().subscribe({
      next: (p) => this.vue.set(p),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected choisir(changement: MatCheckboxChange): void {
    const recevoir = changement.checked;
    this.erreur.set(null);
    this.enregistre.set(false);
    this.envoi.set(true);
    this.api.preferences(recevoir).subscribe({
      next: (p) => {
        this.vue.set(p);
        this.envoi.set(false);
        this.enregistre.set(true);
      },
      error: (e: unknown) => {
        this.envoi.set(false);
        // La case revient à l'état enregistré.
        changement.source.checked = !recevoir;
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
