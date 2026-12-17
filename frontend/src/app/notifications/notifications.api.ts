import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface Notification {
  id: number;
  titre: string;
  message: string;
  /** Chemin de la page concernée, par exemple « /jalons ». */
  lien: string;
  creeLe: string;
  lue: boolean;
}

export interface MesNotifications {
  nonLues: number;
  notifications: Notification[];
  /** Il reste des notifications plus anciennes. */
  suivante: boolean;
}

export interface Compteur {
  nonLues: number;
}

/** Événement « notification » du flux : la nouvelle et le compteur à jour. */
export interface Nouvelle {
  nonLues: number;
  notification: Notification;
}

@Injectable({ providedIn: 'root' })
export class NotificationsApi {
  private readonly http = inject(HttpClient);

  liste(page: number, taille: number): Observable<MesNotifications> {
    return this.http.get<MesNotifications>('/api/notifications', { params: { page, taille } });
  }

  marquerLue(id: number): Observable<Compteur> {
    return this.http.put<Compteur>(`/api/notifications/${id}/lue`, null);
  }

  toutMarquerLu(): Observable<Compteur> {
    return this.http.put<Compteur>('/api/notifications/lues', null);
  }
}
