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
}
