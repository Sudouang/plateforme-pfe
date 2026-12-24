import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { Role } from '../core/auth/auth.service';

export interface Profil {
  id: number;
  nom: string;
  prenom: string;
  email: string;
  role: Role;
  /** Recevoir aussi par e-mail les avis secondaires (US-33). */
  courrielsSecondaires: boolean;
  /** Spécialités d'un enseignant ou d'un responsable (US-74) ; null pour les autres rôles. */
  specialites: string[] | null;
}

@Injectable({ providedIn: 'root' })
export class ProfilApi {
  private readonly http = inject(HttpClient);

  profil(): Observable<Profil> {
    return this.http.get<Profil>('/api/profil');
  }

  preferences(courrielsSecondaires: boolean): Observable<Profil> {
    return this.http.put<Profil>('/api/profil/preferences', { courrielsSecondaires });
  }

  /** US-74 : remplace toutes les spécialités de l'utilisateur connecté. */
  specialites(specialites: string[]): Observable<Profil> {
    return this.http.put<Profil>('/api/profil/specialites', { specialites });
  }

  /** US-74 : domaines des sujets, proposés pendant la saisie. */
  suggestions(): Observable<string[]> {
    return this.http.get<string[]>('/api/profil/specialites/suggestions');
  }
}
