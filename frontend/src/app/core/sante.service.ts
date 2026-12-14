import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Réponse de la sonde de santé de l'API (Spring Boot Actuator). */
export interface EtatSante {
  status: 'UP' | 'DOWN' | string;
}

/** Interroge l'API pour savoir si elle est joignable. */
@Injectable({ providedIn: 'root' })
export class SanteService {
  private readonly http = inject(HttpClient);

  verifier(): Observable<EtatSante> {
    return this.http.get<EtatSante>('/actuator/health');
  }
}
