import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Appels publics liés au mot de passe (US-09). */
@Injectable({ providedIn: 'root' })
export class MotDePasseApi {
  private readonly http = inject(HttpClient);

  /** Le serveur répond toujours 202, que l'adresse existe ou non. */
  demanderReinitialisation(email: string): Observable<void> {
    return this.http.post<void>('/api/auth/mot-de-passe-oublie', { email: email.trim() });
  }

  definir(jeton: string, motDePasse: string): Observable<void> {
    return this.http.post<void>('/api/auth/mot-de-passe', { jeton, motDePasse });
  }
}
