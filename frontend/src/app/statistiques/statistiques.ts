import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { messageErreurApi } from '../admin/messages';
import { Charge, Domaine, Statistiques as Vue, StatistiquesApi } from './statistiques.api';
import { Etiquette } from '../commun/etiquette';
import { BarreProgression } from '../commun/barre-progression';
import { CarteIndicateur } from '../commun/carte-indicateur';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';

/** « 1 projet », « 3 étudiants »… */
export function compte(n: number, mot: string): string {
  return `${n} ${mot}${n > 1 ? 's' : ''}`;
}

/** Vœux du domaine le plus demandé : la barre de chaque domaine s'y rapporte. */
export function maxVoeux(domaines: Domaine[]): number {
  return Math.max(0, ...domaines.map((d) => d.voeux));
}

/** Détail de la carte « Taux d'affectation » : étudiants affectés et projets formés. */
export function detailAffectation(f: Vue['filieres'][number]): string {
  const a = f.affectation;
  return `${a.affectes} étudiant${a.affectes > 1 ? 's' : ''} sur ${a.etudiants} · ${compte(a.projets, 'projet')}`;
}

/** Ce qui reste à l'encadrant : « Dépassement de 1 », « 2 places libres », « Pas de capacité fixée ». */
export function marge(c: Charge): string {
  if (c.capacite === null) {
    return 'Pas de capacité fixée';
  }
  if (c.depassement) {
    return `Dépassement de ${c.projets - c.capacite}`;
  }
  const libres = c.capacite - c.projets;
  return libres === 0 ? 'Complet' : `${compte(libres, 'place')} ${libres > 1 ? 'libres' : 'libre'}`;
}

/**
 * « Statistiques » (US-36) : pour chaque filière du responsable (toutes pour l'administrateur), le
 * taux d'affectation, l'état des sujets, l'offre et la demande par domaine et la charge des
 * encadrants, toutes filières confondues, face à leur capacité. Barres de la charte : US-66.
 */
@Component({
  selector: 'app-statistiques',
  imports: [
    MatButtonModule,
    MatIconModule,
    Etiquette,
    BarreProgression,
    CarteIndicateur,
    EnTeteCarte,
    EtatVide,
  ],
  templateUrl: './statistiques.html',
  styleUrls: ['../admin/structure/structure.scss', './statistiques.scss'],
})
export class Statistiques implements OnInit {
  private readonly api = inject(StatistiquesApi);

  protected readonly vue = signal<Vue | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly maxVoeux = maxVoeux;
  protected readonly marge = marge;
  protected readonly compte = compte;
  protected readonly detailAffectation = detailAffectation;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.statistiques().subscribe({
      next: (v) => this.vue.set(v),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }
}
