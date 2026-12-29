import { LiveAnnouncer } from '@angular/cdk/a11y';
import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  afterNextRender,
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  input,
  OnInit,
  signal,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { messageErreurApi } from '../admin/messages';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { GrilleEvaluationApi, GrilleFiliere } from './grille-evaluation.api';

/** Un critère en cours de saisie ; « cle » le distingue dans la liste, même sans id. */
export interface Ligne {
  cle: number;
  id: number | null;
  libelle: string;
  /** Texte saisi : vide ou non numérique tant que l'utilisateur n'a pas fini. */
  ponderation: string;
}

/** La pondération saisie, ou null si ce n'est pas un nombre. */
function nombre(saisie: string): number | null {
  const n = Number(saisie.trim().replace(',', '.'));
  return saisie.trim() === '' || !Number.isFinite(n) ? null : n;
}

/** « Total : 95 % — il manque 5 % » : l'écart est écrit, jamais montré par la couleur seule. */
export function phraseTotal(total: number): string {
  const pourcent = (n: number) => `${n.toLocaleString('fr-FR', { maximumFractionDigits: 2 })} %`;
  if (total === 100) {
    return 'Total : 100 % — le compte est bon';
  }
  return total < 100
    ? `Total : ${pourcent(total)} — il manque ${pourcent(100 - total)}`
    : `Total : ${pourcent(total)} — il y a ${pourcent(total - 100)} de trop`;
}

/**
 * La grille d'évaluation d'une filière (US-49). « Enregistrer » reste toujours utilisable : les
 * règles sont vérifiées par le serveur, qui explique ce qu'il refuse, et la saisie est conservée.
 */
@Component({
  selector: 'app-grille-filiere',
  imports: [DatePipe, MatButtonModule, MatIconModule, EnTeteCarte, EtatVide],
  templateUrl: './grille-filiere.html',
  styleUrls: ['../admin/structure/structure.scss', './grille-filiere.scss'],
})
export class GrilleFiliereCarte implements OnInit {
  private readonly api = inject(GrilleEvaluationApi);
  private readonly notification = inject(MatSnackBar);
  private readonly annonces = inject(LiveAnnouncer);
  private readonly injector = inject(Injector);
  private readonly hote = inject<ElementRef<HTMLElement>>(ElementRef);
  private prochaineCle = 1;

  readonly initiale = input.required<GrilleFiliere>();

  /** La grille telle qu'enregistrée, puis les lignes en cours de saisie. */
  protected readonly grille = signal<GrilleFiliere | null>(null);
  protected readonly lignes = signal<Ligne[]>([]);
  protected readonly envoi = signal(false);
  protected readonly erreur = signal<string | null>(null);
  /** Quelqu'un d'autre a enregistré entre-temps : il faut recharger avant de recommencer. */
  protected readonly perimee = signal(false);

  /** Arrondi au centième : 33,3 + 33,3 + 33,4 donnerait sinon 99,99999999999999. */
  protected readonly total = computed(() => {
    const somme = this.lignes().reduce((t, l) => t + (nombre(l.ponderation) ?? 0), 0);
    return Math.round(somme * 100) / 100;
  });
  protected readonly phraseTotal = computed(() => phraseTotal(this.total()));
  protected readonly modifiee = computed(() => {
    const enregistres = this.grille()?.criteres ?? [];
    const lignes = this.lignes();
    return (
      lignes.length !== enregistres.length ||
      lignes.some((l, i) => {
        const c = enregistres[i];
        return (
          l.id !== c.id || l.libelle.trim() !== c.libelle || nombre(l.ponderation) !== c.ponderation
        );
      })
    );
  });

  ngOnInit(): void {
    this.afficher(this.initiale());
  }

  private afficher(g: GrilleFiliere): void {
    this.grille.set(g);
    this.lignes.set(
      g.criteres.map((c) => ({
        cle: this.prochaineCle++,
        id: c.id,
        libelle: c.libelle,
        ponderation: String(c.ponderation),
      })),
    );
    this.erreur.set(null);
    this.perimee.set(false);
  }

  protected saisir(cle: number, maj: Partial<Ligne>): void {
    this.lignes.update((l) => l.map((x) => (x.cle === cle ? { ...x, ...maj } : x)));
  }

  protected ajouter(): void {
    const cle = this.prochaineCle++;
    this.lignes.update((l) => [...l, { cle, id: null, libelle: '', ponderation: '' }]);
    this.focaliser(`[data-libelle="${cle}"]`);
  }

  protected retirer(ligne: Ligne, rang: number): void {
    this.lignes.update((l) => l.filter((x) => x.cle !== ligne.cle));
    this.annonces.announce(`${this.nom(ligne, rang)} retiré. ${this.phraseTotal()}.`);
    // Le bouton disparaît avec sa ligne : le focus va sur la suivante, la dernière, ou « Ajouter ».
    const voisine = this.lignes()[Math.min(rang, this.lignes().length - 1)];
    this.focaliser(voisine ? `[data-libelle="${voisine.cle}"]` : '[data-ajouter]');
  }

  protected deplacer(ligne: Ligne, rang: number, pas: -1 | 1): void {
    const arrivee = rang + pas;
    if (arrivee < 0 || arrivee >= this.lignes().length) {
      return;
    }
    this.lignes.update((l) => {
      const suite = l.filter((x) => x.cle !== ligne.cle);
      suite.splice(arrivee, 0, ligne);
      return suite;
    });
    this.annonces.announce(
      `${this.nom(ligne, rang)} : position ${arrivee + 1} sur ${this.lignes().length}.`,
    );
    // Le focus suit le critère, pour le déplacer de plusieurs rangs sans le chercher.
    this.focaliser(`[data-deplacer="${ligne.cle}:${pas}"]`);
  }

  protected nom(ligne: Ligne, rang: number): string {
    return ligne.libelle.trim() || `Critère ${rang + 1}`;
  }

  protected annuler(g: GrilleFiliere): void {
    this.afficher(g);
    this.focaliser('[data-ajouter]');
  }

  protected enregistrer(g: GrilleFiliere): void {
    if (this.envoi()) {
      return;
    }
    this.envoi.set(true);
    this.erreur.set(null);
    const criteres = this.lignes().map((l) => ({
      id: l.id,
      libelle: l.libelle.trim(),
      ponderation: nombre(l.ponderation),
    }));
    this.api.enregistrer(g.filiereId, g.version, criteres).subscribe({
      next: (maj) => {
        this.envoi.set(false);
        this.afficher(maj);
        this.notification.open(`Grille d'évaluation de ${maj.code} enregistrée.`, 'OK', {
          duration: 5000,
        });
      },
      error: (e: unknown) => {
        this.envoi.set(false);
        this.perimee.set(e instanceof HttpErrorResponse && e.status === 409);
        this.signaler(e);
      },
    });
  }

  /** Après un conflit : la grille enregistrée par l'autre personne remplace la saisie. */
  protected recharger(g: GrilleFiliere): void {
    this.api.lire(g.filiereId).subscribe({
      next: (maj) => {
        this.afficher(maj);
        this.focaliser('[data-ajouter], [data-bloquee]');
      },
      error: (e: unknown) => this.signaler(e),
    });
  }

  private signaler(e: unknown): void {
    this.erreur.set(messageErreurApi(e));
    this.focaliser('.alerte');
  }

  private focaliser(selecteur: string): void {
    afterNextRender(() => this.hote.nativeElement.querySelector<HTMLElement>(selecteur)?.focus(), {
      injector: this.injector,
    });
  }
}
