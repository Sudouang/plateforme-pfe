import { HttpClient } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';

export type Role = 'ETUDIANT' | 'ENSEIGNANT' | 'RESPONSABLE' | 'ADMINISTRATEUR' | 'ENCADRANT_EXTERNE';

export interface UtilisateurConnecte {
  id: number;
  nom: string;
  prenom: string;
  email: string;
  role: Role;
}

export interface Session {
  jeton: string;
  /** Date ISO 8601 renvoyée par l'API. */
  expiration: string;
  utilisateur: UtilisateurConnecte;
}

export const LIBELLES_ROLES: Record<Role, string> = {
  ETUDIANT: 'Étudiant',
  ENSEIGNANT: 'Enseignant',
  RESPONSABLE: 'Responsable',
  ADMINISTRATEUR: 'Administrateur',
  ENCADRANT_EXTERNE: 'Encadrant externe',
};

const CLE_STOCKAGE = 'pfe.session';

/**
 * Session de l'utilisateur connecté (US-08).
 * Le jeton est gardé dans sessionStorage : il disparaît à la fermeture de l'onglet.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly session = signal<Session | null>(lireSession());

  readonly utilisateur = computed(() => this.session()?.utilisateur ?? null);
  readonly estConnecte = computed(() => this.session() !== null);

  connexion(email: string, motDePasse: string): Observable<Session> {
    return this.http
      .post<Session>('/api/auth/connexion', { email: email.trim(), motDePasse })
      .pipe(tap((s) => this.enregistrer(s)));
  }

  deconnexion(): void {
    sessionStorage.removeItem(CLE_STOCKAGE);
    this.session.set(null);
  }

  /** Jeton valide, ou null s'il est absent ou expiré (la session est alors fermée). */
  jeton(): string | null {
    const s = this.session();
    if (!s) {
      return null;
    }
    if (Date.parse(s.expiration) <= Date.now()) {
      this.deconnexion();
      return null;
    }
    return s.jeton;
  }

  aLeRole(...roles: Role[]): boolean {
    const u = this.utilisateur();
    return u !== null && roles.includes(u.role);
  }

  private enregistrer(s: Session): void {
    sessionStorage.setItem(CLE_STOCKAGE, JSON.stringify(s));
    this.session.set(s);
  }
}

function lireSession(): Session | null {
  try {
    const brut = sessionStorage.getItem(CLE_STOCKAGE);
    const s = brut ? (JSON.parse(brut) as Session) : null;
    return s && Date.parse(s.expiration) > Date.now() ? s : null;
  } catch {
    return null;
  }
}
