import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { messageErreurApi } from '../admin/messages';
import { Charge, Domaine, Statistiques as Vue, StatistiquesApi } from './statistiques.api';
import { Etiquette } from '../commun/etiquette';
import { CarteIndicateur } from '../commun/carte-indicateur';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';

/** « 1 projet », « 3 étudiants »… */
export function compte(n: number, mot: string): string {
  return `${n} ${mot}${n > 1 ? 's' : ''}`;
}

/** Largeur de la barre des vœux d'un domaine, relative au domaine le plus demandé. */
export function largeur(d: Domaine, domaines: Domaine[]): number {
  const max = Math.max(0, ...domaines.map((x) => x.voeux));
  return max === 0 ? 0 : Math.round((d.voeux * 100) / max);
}

/** Ce qui reste à l'encadrant : « Dépassement de 1 », « 2 places libres », « Pas de capacité fixée ». */
/** Détail de la carte « Taux d'affectation » : étudiants affectés et projets formés. */
export function detailAffectation(f: Vue['filieres'][number]): string {
  const a = f.affectation;
  return `${a.affectes} étudiant${a.affectes > 1 ? 's' : ''} sur ${a.etudiants} · ${compte(a.projets, 'projet')}`;
}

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
 * encadrants, toutes filières confondues, face à leur capacité.
 */
@Component({
  selector: 'app-statistiques',
  imports: [MatButtonModule, MatIconModule, Etiquette, CarteIndicateur, EnTeteCarte, EtatVide],
  templateUrl: './statistiques.html',
  styleUrls: ['../admin/structure/structure.scss', './statistiques.scss'],
})
export class Statistiques implements OnInit {
  private readonly api = inject(StatistiquesApi);

  protected readonly vue = signal<Vue | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly largeur = largeur;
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
