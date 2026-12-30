import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { Role } from '../core/auth/auth.service';

/** Comptes d'un rôle ; connexions comptées parmi les comptes actifs. */
export interface ComptesRole {
  role: Role;
  actifs: number;
  desactives: number;
  connectesRecemment: number;
  jamaisConnectes: number;
}

export interface ComptesFiliere {
  id: number;
  code: string;
  nom: string;
  active: boolean;
  etudiants: number;
  /** Parmi eux, ceux qui ont soutenu une année passée et ne sont pas réinscrits (US-80). */
  dejaSoutenu: number;
  connectesRecemment: number;
  jamaisConnectes: number;
}

export interface ComptesDepartement {
  id: number;
  code: string;
  nom: string;
  actif: boolean;
  enseignants: number;
  responsables: number;
  filieres: ComptesFiliere[];
}

export interface Activite {
  sujetsSoumis: number;
  livrablesDeposes: number;
  relectures: number;
  reunions: number;
  nouveauxComptes: number;
}

export interface TableauAdministrateur {
  comptesActifs: number;
  joursConnexion: number;
  roles: ComptesRole[];
  departements: ComptesDepartement[];
  joursActivite: number;
  activite: Activite;
}

@Injectable({ providedIn: 'root' })
export class TableauAdministrateurApi {
  private readonly http = inject(HttpClient);

  tableau(): Observable<TableauAdministrateur> {
    return this.http.get<TableauAdministrateur>('/api/tableau-de-bord/administrateur');
  }
}
