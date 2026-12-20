import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { Jalons, JalonsFiliere, JalonsApi, LigneJalon, MAX_JALONS } from './jalons.api';
import { Etiquette } from '../commun/etiquette';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';

/** Un jalon en cours de saisie ; « cle » le distingue dans la liste, même sans id. */
export interface Brouillon {
  cle: number;
  id: number | null;
  nom: string;
  dateLimite: string;
}

/** Aujourd'hui au format des champs date (aaaa-mm-jj), heure locale. */
function aujourdhui(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/**
 * Premier problème de la liste saisie, dans l'ordre où le serveur le signalerait ; null si elle peut
 * être enregistrée. Les jalons sont envoyés triés par date : il suffit que les dates diffèrent.
 */
export function probleme(
  lignes: Brouillon[],
  enregistres: JalonsFiliere['jalons'],
  debut: string,
  fin: string,
  jour: string,
): string | null {
  if (lignes.length > MAX_JALONS) {
    return `Une filière compte au plus ${MAX_JALONS} jalons.`;
  }
  const noms = new Set<string>();
  const dates = new Set<string>();
  for (const l of lignes) {
    const nom = l.nom.trim();
    if (nom === '') {
      return 'Chaque jalon doit avoir un nom.';
    }
    if (nom.length > 100) {
      return `Le nom « ${nom.slice(0, 30)}… » dépasse 100 caractères.`;
    }
    if (noms.has(nom.toLowerCase())) {
      return `Deux jalons portent le nom « ${nom} ».`;
    }
    noms.add(nom.toLowerCase());
    if (l.dateLimite === '') {
      return `Fixez la date du jalon « ${nom} ».`;
    }
    if (l.dateLimite < debut || l.dateLimite > fin) {
      return `La date du jalon « ${nom} » doit tomber dans l'année universitaire.`;
    }
    const avant = enregistres.find((j) => j.id === l.id)?.dateLimite;
    if (l.dateLimite !== avant && l.dateLimite < jour) {
      return `La date du jalon « ${nom} » est déjà passée.`;
    }
    if (dates.has(l.dateLimite)) {
      return `Deux jalons tombent le même jour : les jalons se suivent.`;
    }
    dates.add(l.dateLimite);
  }
  return null;
}

/**
 * « Jalons par filière » : le responsable de la filière (ou l'administrateur) fixe les jalons de
 * l'année active (US-26). Les quatre jalons du cahier des charges sont proposés ; il les renomme,
 * en retire ou en ajoute. Étudiants et encadrants de la filière sont prévenus par e-mail.
 */
@Component({
  selector: 'app-jalons-filieres',
  imports: [DatePipe, MatButtonModule, MatIconModule, RouterLink, Etiquette, EnTeteCarte, EtatVide],
  templateUrl: './jalons-filieres.html',
  styleUrls: ['../admin/structure/structure.scss', './jalons-filieres.scss'],
})
export class JalonsFilieres implements OnInit {
  private readonly api = inject(JalonsApi);
  private readonly notification = inject(MatSnackBar);
  private prochaineCle = 1;

  protected readonly aujourdhui = aujourdhui();
  protected readonly max = MAX_JALONS;
  protected readonly jalons = signal<Jalons | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly envoi = signal<number | null>(null);
  /** Liste saisie par filière, avant enregistrement. */
  protected readonly brouillons = signal<Record<number, Brouillon[]>>({});

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.jalons().subscribe({
      next: (j) => {
        this.jalons.set(j);
        this.brouillons.set(
          Object.fromEntries(j.filieres.map((f) => [f.filiereId, this.depart(f, j.proposes)])),
        );
      },
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  /** Les jalons enregistrés, ou les jalons proposés (sans date) pour une filière qui n'en a pas. */
  private depart(f: JalonsFiliere, proposes: string[]): Brouillon[] {
    if (f.jalons.length > 0) {
      return f.jalons.map((j) => ({
        cle: this.prochaineCle++,
        id: j.id,
        nom: j.nom,
        dateLimite: j.dateLimite,
      }));
    }
    return proposes.map((nom) => ({ cle: this.prochaineCle++, id: null, nom, dateLimite: '' }));
  }

  protected lignes(f: JalonsFiliere): Brouillon[] {
    return this.brouillons()[f.filiereId] ?? [];
  }

  private changer(f: JalonsFiliere, maj: (l: Brouillon[]) => Brouillon[]): void {
    this.brouillons.update((b) => ({ ...b, [f.filiereId]: maj(b[f.filiereId] ?? []) }));
  }

  protected saisirNom(f: JalonsFiliere, cle: number, nom: string): void {
    this.changer(f, (l) => l.map((x) => (x.cle === cle ? { ...x, nom } : x)));
  }

  protected saisirDate(f: JalonsFiliere, cle: number, dateLimite: string): void {
    this.changer(f, (l) => l.map((x) => (x.cle === cle ? { ...x, dateLimite } : x)));
  }

  protected ajouter(f: JalonsFiliere): void {
    this.changer(f, (l) => [...l, { cle: this.prochaineCle++, id: null, nom: '', dateLimite: '' }]);
  }

  protected retirer(f: JalonsFiliere, cle: number): void {
    this.changer(f, (l) => l.filter((x) => x.cle !== cle));
  }

  protected annuler(f: JalonsFiliere): void {
    const j = this.jalons();
    this.changer(f, () => this.depart(f, j?.proposes ?? []));
  }

  /** Vrai si la date enregistrée de ce jalon est dépassée. */
  protected passe(f: JalonsFiliere, l: Brouillon): boolean {
    return f.jalons.find((j) => j.id === l.id)?.passe ?? false;
  }

  /** Vrai quand la filière n'a encore aucun jalon et que la liste affichée est la proposition. */
  protected proposition(f: JalonsFiliere): boolean {
    return f.jalons.length === 0 && this.lignes(f).some((l) => l.id === null);
  }

  protected modifiee(f: JalonsFiliere): boolean {
    const lignes = this.lignes(f);
    if (lignes.length !== f.jalons.length) {
      return true;
    }
    return lignes.some((l, i) => {
      const j = f.jalons[i];
      return l.id !== j.id || l.nom.trim() !== j.nom || l.dateLimite !== j.dateLimite;
    });
  }

  protected probleme(f: JalonsFiliere): string | null {
    const j = this.jalons();
    return j ? probleme(this.lignes(f), f.jalons, j.debutAnnee, j.finAnnee, this.aujourdhui) : null;
  }

  protected enregistrer(f: JalonsFiliere): void {
    const lignes: LigneJalon[] = [...this.lignes(f)]
      .sort((a, b) => a.dateLimite.localeCompare(b.dateLimite))
      .map((l) => ({ id: l.id, nom: l.nom.trim(), dateLimite: l.dateLimite }));
    this.envoi.set(f.filiereId);
    this.api.definir(f.filiereId, lignes).subscribe({
      next: (maj) => {
        this.envoi.set(null);
        this.jalons.update((j) =>
          j
            ? { ...j, filieres: j.filieres.map((x) => (x.filiereId === maj.filiereId ? maj : x)) }
            : j,
        );
        this.changer(maj, () => this.depart(maj, this.jalons()?.proposes ?? []));
        this.notification.open(
          `Jalons de ${f.code} enregistrés. Étudiants et encadrants de la filière sont prévenus par e-mail.`,
          'OK',
          { duration: 6000 },
        );
      },
      error: (e: unknown) => {
        this.envoi.set(null);
        this.notification.open(messageErreurApi(e), 'Fermer', { duration: 8000 });
      },
    });
  }
}
