import { ChangeDetectionStrategy, Component, DOCUMENT, inject, signal } from '@angular/core';
import { FETCH } from '../commun/fetch';

/**
 * La coquille n'a pas pu être chargée : réseau coupé, ou nouvelle version déployée pendant que la page
 * était ouverte (ses anciens fichiers n'existent plus). « Réessayer » recharge toute la page, car seul
 * un nouvel index.html connaît les fichiers en ligne ; la session, gardée dans l'onglet, est conservée.
 * Le serveur est d'abord interrogé : recharger sans réseau mènerait à la page d'erreur du navigateur.
 */
@Component({
  selector: 'app-echec-chargement',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p role="alert">{{ message() }}</p>
    <button type="button" [attr.aria-disabled]="enCours()" (click)="reessayer()">
      {{ enCours() ? 'Vérification…' : 'Réessayer' }}
    </button>
  `,
  styleUrl: './echec-chargement.scss',
})
export class EchecChargement {
  private readonly fetch = inject(FETCH);
  private readonly document = inject(DOCUMENT);

  protected readonly enCours = signal(false);
  protected readonly message = signal(
    'L’application n’a pas pu se charger entièrement. Vérifiez votre connexion à Internet, puis réessayez.',
  );

  protected async reessayer(): Promise<void> {
    if (this.enCours()) {
      return;
    }
    this.enCours.set(true);
    if (await this.serveurJoignable()) {
      this.document.defaultView?.location.reload();
      return;
    }
    this.enCours.set(false);
    this.message.set(
      `Le serveur ne répond toujours pas (essai de ${new Date().toLocaleTimeString('fr')}). ` +
        'Vérifiez votre connexion à Internet, puis réessayez.',
    );
  }

  private async serveurJoignable(): Promise<boolean> {
    try {
      return (await this.fetch(this.document.baseURI, { cache: 'no-store' })).ok;
    } catch {
      return false;
    }
  }
}
