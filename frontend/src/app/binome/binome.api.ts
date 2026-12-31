import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Un étudiant tel que ses camarades le voient (le matricule n'est fourni que dans la recherche). */
export interface Etudiant {
  id: number;
  prenom: string;
  nom: string;
  matricule: string | null;
}

export interface InvitationVue {
  id: number;
  /** L'invité pour une invitation envoyée, l'auteur pour une invitation reçue. */
  etudiant: Etudiant;
  dateEnvoi: string;
}

/** Dernier refus reçu par l'auteur d'une invitation (US-21). */
export interface Refus {
  etudiant: Etudiant;
  date: string;
  motif: string | null;
}

/** Longueur maximale du motif d'un refus. */
export const MOTIF_MAX = 500;

/** État du binôme de l'étudiant connecté (US-20, US-21). */
export interface MonBinome {
  annee: string;
  filiere: string;
  /** Faux quand le responsable de la filière veut que chacun réalise son PFE seul cette année. */
  binomesAutorises: boolean;
  membres: Etudiant[];
  complet: boolean;
  invitationEnvoyee: InvitationVue | null;
  /** Dernier refus reçu, tant que l'étudiant est seul et n'attend aucune réponse. */
  dernierRefus: Refus | null;
  invitationsRecues: InvitationVue[];
  /** Année du projet que l'étudiant reprend (US-80) ; son groupe ne change alors plus. */
  reprisDe?: string | null;
  /** Année où l'étudiant a soutenu, s'il n'est pas réinscrit cette année (US-80) ; sinon null. */
  dejaSoutenu?: string | null;
}

@Injectable({ providedIn: 'root' })
export class BinomeApi {
  private readonly http = inject(HttpClient);

  etat(): Observable<MonBinome> {
    return this.http.get<MonBinome>('/api/binome');
  }

  camarades(): Observable<Etudiant[]> {
    return this.http.get<Etudiant[]>('/api/binome/camarades');
  }

  inviter(etudiantId: number): Observable<MonBinome> {
    return this.http.post<MonBinome>('/api/binome/invitation', { etudiantId });
  }

  annuler(): Observable<MonBinome> {
    return this.http.delete<MonBinome>('/api/binome/invitation');
  }

  accepter(invitationId: number): Observable<MonBinome> {
    return this.http.post<MonBinome>(`/api/binome/invitations/${invitationId}/acceptation`, null);
  }

  refuser(invitationId: number, motif: string): Observable<MonBinome> {
    return this.http.post<MonBinome>(`/api/binome/invitations/${invitationId}/refus`, {
      motif: motif.trim() === '' ? null : motif.trim(),
    });
  }
}

/** Minuscules, sans accents ni espaces en trop, pour chercher « fatime » dans « Fatimé ». */
export function normaliser(texte: string): string {
  return texte
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toLowerCase()
    .split(' ')
    .filter((m) => m !== '')
    .join(' ');
}
