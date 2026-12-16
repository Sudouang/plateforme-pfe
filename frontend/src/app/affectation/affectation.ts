import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTabsModule } from '@angular/material/tabs';
import { messageErreurApi } from '../admin/messages';
import {
  AffectationApi,
  FiliereAffectation,
  FilieresAffectation,
  MoyenneEtudiant,
  Moyennes,
  ResultatAffectation,
} from './affectation.api';
import { DonneesImportMoyennes, ImportMoyennesDialog } from './import-moyennes-dialog';

/** « 1er », « 2e »… */
export function ordinal(n: number): string {
  return n === 1 ? '1er' : `${n}e`;
}

/** Une moyenne saisie : un nombre de 0 à 20 à deux décimales au plus, ou vide pour l'effacer. */
export function lireMoyenne(texte: string): number | null | undefined {
  const t = texte.trim().replace(',', '.');
  if (t === '') {
    return null;
  }
  if (!/^\d{1,2}(\.\d{1,2})?$/.test(t)) {
    return undefined;
  }
  const n = Number(t);
  return n <= 20 ? n : undefined;
}

/**
 * « Affectation » (US-23) : pour chaque filière de son périmètre, le responsable (ou
 * l'administrateur) saisit ou importe les moyennes, puis lance l'affectation une fois les vœux
 * clos. Les groupes passent par ordre de mérite et reçoivent leur meilleur vœu encore libre.
 */
@Component({
  selector: 'app-affectation',
  imports: [DatePipe, DecimalPipe, MatButtonModule, MatIconModule, MatTabsModule],
  templateUrl: './affectation.html',
  styleUrls: ['../admin/structure/structure.scss', './affectation.scss'],
})
export class Affectation implements OnInit {
  private readonly api = inject(AffectationApi);
  private readonly dialogue = inject(MatDialog);
  private readonly notification = inject(MatSnackBar);

  protected readonly ordinal = ordinal;
  protected readonly filieres = signal<FilieresAffectation | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly choisie = signal<FiliereAffectation | null>(null);
  protected readonly resultat = signal<ResultatAffectation | null>(null);
  protected readonly moyennes = signal<Moyennes | null>(null);
  protected readonly erreurDetail = signal<string | null>(null);
  protected readonly lancement = signal(false);
  protected readonly onglet = signal(0);
  /** Moyenne tapée par étudiant, avant enregistrement. */
  protected readonly saisies = signal<Record<number, string>>({});
  protected readonly envoi = signal<number | null>(null);

  protected readonly bilan = computed(() => {
    const r = this.resultat();
    if (!r?.lancement) {
      return null;
    }
    const affectes = r.lignes.filter((l) => l.sujet).length;
    return {
      affectes,
      nonAffectes: r.lignes.length - affectes,
      premierVoeu: r.lignes.filter((l) => l.rangVoeu === 1).length,
    };
  });

  protected readonly peutLancer = computed(() => {
    const r = this.resultat();
    return !!r && r.voeuxClos && r.groupesAvecVoeux > 0 && r.moyennesManquantes.length === 0;
  });

  protected readonly moyennesSaisies = computed(
    () => this.moyennes()?.etudiants.filter((e) => e.moyenne !== null).length ?? 0,
  );

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.filieres().subscribe({
      next: (f) => {
        this.filieres.set(f);
        const courante = this.choisie();
        const suivante =
          f.filieres.find((x) => x.filiereId === courante?.filiereId) ??
          (f.filieres.length === 1 ? f.filieres[0] : null);
        if (suivante && suivante.filiereId !== courante?.filiereId) {
          this.choisir(suivante);
        } else if (suivante) {
          this.choisie.set(suivante);
        }
      },
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected choisir(f: FiliereAffectation): void {
    this.choisie.set(f);
    this.resultat.set(null);
    this.moyennes.set(null);
    this.onglet.set(0);
    this.chargerDetail();
  }

  protected chargerDetail(): void {
    const f = this.choisie();
    if (!f) {
      return;
    }
    this.erreurDetail.set(null);
    this.api.resultat(f.filiereId).subscribe({
      next: (r) => this.resultat.set(r),
      error: (e: unknown) => this.erreurDetail.set(messageErreurApi(e)),
    });
    this.api.moyennes(f.filiereId).subscribe({
      next: (m) => {
        this.moyennes.set(m);
        this.saisies.set(
          Object.fromEntries(m.etudiants.map((e) => [e.etudiantId, this.affichee(e.moyenne)])),
        );
      },
      error: (e: unknown) => this.erreurDetail.set(messageErreurApi(e)),
    });
  }

  protected lancer(): void {
    const r = this.resultat();
    if (!r) {
      return;
    }
    if (
      r.lancement &&
      !confirm(
        `Relancer l'affectation de ${r.code} remplace le résultat actuel. ` +
          'Les ex aequo seront départagés par un nouveau tirage au sort. Continuer ?',
      )
    ) {
      return;
    }
    this.lancement.set(true);
    this.api.lancer(r.filiereId).subscribe({
      next: (nouveau) => {
        this.lancement.set(false);
        this.resultat.set(nouveau);
        this.charger();
        const affectes = nouveau.lignes.filter((l) => l.sujet).length;
        this.notification.open(
          `Affectation de ${nouveau.code} terminée : ${affectes} groupe${affectes > 1 ? 's' : ''} ` +
            `sur ${nouveau.lignes.length} ${affectes > 1 ? 'ont' : 'a'} un sujet.`,
          'OK',
          { duration: 6000 },
        );
      },
      error: (e: unknown) => {
        this.lancement.set(false);
        this.notification.open(messageErreurApi(e), 'Fermer', { duration: 10000 });
      },
    });
  }

  protected saisir(e: MoyenneEtudiant, valeur: string): void {
    this.saisies.update((s) => ({ ...s, [e.etudiantId]: valeur }));
  }

  protected modifiee(e: MoyenneEtudiant): boolean {
    return (this.saisies()[e.etudiantId] ?? '').trim() !== this.affichee(e.moyenne);
  }

  protected invalide(e: MoyenneEtudiant): boolean {
    return lireMoyenne(this.saisies()[e.etudiantId] ?? '') === undefined;
  }

  protected enregistrer(e: MoyenneEtudiant): void {
    const f = this.choisie();
    const valeur = lireMoyenne(this.saisies()[e.etudiantId] ?? '');
    if (!f || valeur === undefined) {
      return;
    }
    this.envoi.set(e.etudiantId);
    this.api.saisir(f.filiereId, e.etudiantId, valeur).subscribe({
      next: (maj) => {
        this.envoi.set(null);
        this.moyennes.update((m) =>
          m
            ? {
                ...m,
                etudiants: m.etudiants.map((x) => (x.etudiantId === maj.etudiantId ? maj : x)),
              }
            : m,
        );
        this.saisies.update((s) => ({ ...s, [maj.etudiantId]: this.affichee(maj.moyenne) }));
        this.api.resultat(f.filiereId).subscribe((r) => this.resultat.set(r));
      },
      error: (err: unknown) => {
        this.envoi.set(null);
        this.notification.open(messageErreurApi(err), 'Fermer', { duration: 8000 });
      },
    });
  }

  protected importer(): void {
    const f = this.choisie();
    if (!f) {
      return;
    }
    this.dialogue
      .open<ImportMoyennesDialog, DonneesImportMoyennes, number>(ImportMoyennesDialog, {
        data: { filiereId: f.filiereId, code: f.code },
        maxWidth: '95vw',
      })
      .afterClosed()
      .subscribe((nombre) => {
        if (nombre) {
          this.notification.open(
            `${nombre} moyenne${nombre > 1 ? 's' : ''} enregistrée${nombre > 1 ? 's' : ''}.`,
            'OK',
            { duration: 5000 },
          );
          this.chargerDetail();
        }
      });
  }

  /** Une moyenne telle qu'on la tape : « 12,5 ». */
  private affichee(moyenne: number | null): string {
    return moyenne === null ? '' : String(moyenne).replace('.', ',');
  }
}
