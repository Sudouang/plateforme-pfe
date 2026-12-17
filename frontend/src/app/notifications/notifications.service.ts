import { effect, inject, Injectable, InjectionToken, signal, untracked } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, of, tap } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { Compteur, Notification, NotificationsApi, Nouvelle } from './notifications.api';

/** fetch du navigateur, remplacé dans les tests. */
export const FETCH = new InjectionToken<typeof fetch>('fetch', {
  providedIn: 'root',
  factory: () => globalThis.fetch.bind(globalThis),
});

/** Délai avant de rouvrir un flux coupé (réseau, redémarrage du serveur, fin des 30 minutes). */
export const DELAI_RECONNEXION_MS = 5000;

export interface EvenementFlux {
  nom: string;
  donnees: string;
}

/**
 * Découpe le texte reçu en événements SSE complets (terminés par une ligne vide) ; renvoie aussi
 * le reste, incomplet, à compléter par la suite du flux. Les commentaires (« :ping ») sont ignorés.
 */
export function lireEvenements(tampon: string): { evenements: EvenementFlux[]; reste: string } {
  const blocs = tampon.replaceAll('\r\n', '\n').split('\n\n');
  const reste = blocs.pop() ?? '';
  const evenements: EvenementFlux[] = [];
  for (const bloc of blocs) {
    let nom = 'message';
    const donnees: string[] = [];
    for (const ligne of bloc.split('\n')) {
      if (ligne.startsWith('event:')) {
        nom = ligne.slice(6).trim();
      } else if (ligne.startsWith('data:')) {
        donnees.push(ligne.slice(5).replace(/^ /, ''));
      }
    }
    if (donnees.length > 0) {
      evenements.push({ nom, donnees: donnees.join('\n') });
    }
  }
  return { evenements, reste };
}

/**
 * Notifications de l'utilisateur connecté (US-32) : le nombre de non lues, tenu à jour par un
 * flux SSE ouvert tant que la session dure. EventSource ne sait pas envoyer l'en-tête
 * Authorization : le flux est lu avec fetch.
 */
@Injectable({ providedIn: 'root' })
export class NotificationsService {
  private readonly auth = inject(AuthService);
  private readonly api = inject(NotificationsApi);
  private readonly router = inject(Router);
  private readonly fetch = inject(FETCH);

  /** Nombre de notifications non lues. */
  readonly nonLues = signal(0);
  /** Dernière notification reçue par le flux, pour l'ajouter aux listes affichées. */
  readonly recue = signal<Notification | null>(null);

  private controle: AbortController | null = null;
  private relance: ReturnType<typeof setTimeout> | null = null;

  constructor() {
    effect(() => {
      const connecte = this.auth.estConnecte();
      untracked(() => (connecte ? this.ouvrir() : this.fermer()));
    });
  }

  /** Marque la notification comme lue (si besoin) puis ouvre sa page. */
  ouvrirNotification(n: Notification): Observable<unknown> {
    const lecture: Observable<unknown> = n.lue
      ? of(null)
      : this.api.marquerLue(n.id).pipe(tap((c) => this.nonLues.set(c.nonLues)));
    return lecture.pipe(tap(() => void this.router.navigateByUrl(n.lien)));
  }

  toutMarquerLu(): Observable<Compteur> {
    return this.api.toutMarquerLu().pipe(tap((c) => this.nonLues.set(c.nonLues)));
  }

  private ouvrir(): void {
    this.fermer();
    const jeton = this.auth.jeton();
    if (!jeton) {
      return;
    }
    const controle = new AbortController();
    this.controle = controle;
    this.lire(jeton, controle.signal)
      .catch(() => undefined)
      .finally(() => {
        // Coupé sans que la session se ferme : on rouvre un peu plus tard, avec le jeton du moment.
        if (this.controle === controle && !controle.signal.aborted) {
          this.controle = null;
          this.relance = setTimeout(() => {
            this.relance = null;
            if (this.auth.estConnecte()) {
              this.ouvrir();
            }
          }, DELAI_RECONNEXION_MS);
        }
      });
  }

  private fermer(): void {
    this.controle?.abort();
    this.controle = null;
    if (this.relance) {
      clearTimeout(this.relance);
      this.relance = null;
    }
    if (!this.auth.estConnecte()) {
      this.nonLues.set(0);
      this.recue.set(null);
    }
  }

  private async lire(jeton: string, signal: AbortSignal): Promise<void> {
    const reponse = await this.fetch('/api/notifications/flux', {
      headers: { Authorization: `Bearer ${jeton}`, Accept: 'text/event-stream' },
      signal,
    });
    if (reponse.status === 401) {
      // Jeton refusé : la session n'est plus valable.
      this.auth.deconnexion();
      return;
    }
    if (!reponse.ok || !reponse.body) {
      return;
    }
    const lecteur = reponse.body.pipeThrough(new TextDecoderStream()).getReader();
    let tampon = '';
    for (;;) {
      const { value, done } = await lecteur.read();
      if (done) {
        return;
      }
      const lu = lireEvenements(tampon + value);
      tampon = lu.reste;
      lu.evenements.forEach((e) => this.recevoir(e));
    }
  }

  private recevoir(e: EvenementFlux): void {
    if (e.nom === 'compteur') {
      this.nonLues.set((JSON.parse(e.donnees) as Compteur).nonLues);
    } else if (e.nom === 'notification') {
      const nouvelle = JSON.parse(e.donnees) as Nouvelle;
      this.nonLues.set(nouvelle.nonLues);
      this.recue.set(nouvelle.notification);
    }
  }
}
