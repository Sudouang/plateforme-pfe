import { DatePipe, DecimalPipe, NgTemplateOutlet } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { Observable, of, switchMap } from 'rxjs';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTabsModule } from '@angular/material/tabs';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { enregistrer } from '../sujets/sujets.api';
import {
  AffectationApi,
  AReprendre,
  FiliereAffectation,
  FilieresAffectation,
  LigneAffectation,
  MoyenneEtudiant,
  Moyennes,
  ResultatAffectation,
  SansVoeux,
  Statistiques,
  SujetAffecte,
  SujetLibre,
} from './affectation.api';
import { DonneesImportMoyennes, ImportMoyennesDialog } from './import-moyennes-dialog';
import { Etiquette } from '../commun/etiquette';
import { BarreProgression } from '../commun/barre-progression';
import { CarteIndicateur } from '../commun/carte-indicateur';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { Confirmation } from '../commun/confirmation';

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

/** Sujets libres qui conviennent à un groupe de cette taille (US-24). */
export function sujetsCompatibles(
  libres: SujetLibre[],
  taille: number,
  binomesInterdits: boolean,
): SujetLibre[] {
  return libres.filter((s) => s.nbEtudiants === taille || (binomesInterdits && taille === 1));
}

/** Une barre de la répartition des vœux obtenus. */
export interface BarreRepartition {
  libelle: string;
  nombre: number;
  /** Part des groupes ayant classé des sujets, en %. */
  part: number;
  /** Hors vœux et sans sujet : gris, hors de l'échelle des rangs. */
  neutre: boolean;
}

/** Répartition des groupes ayant classé des sujets selon ce qu'ils ont obtenu (US-25). */
/** Détail de la carte « 1er vœu obtenu » : sur combien de groupes ayant classé des sujets. */
export function detailPremierVoeu(st: Statistiques): string {
  const n = st.parRang[0];
  return `${n} groupe${n > 1 ? 's' : ''} sur ${st.groupesAvecVoeux} ayant classé des sujets`;
}

export function repartition(r: ResultatAffectation): BarreRepartition[] {
  const st = r.statistiques;
  if (!st) {
    return [];
  }
  const base = st.groupesAvecVoeux || 1;
  const barre = (libelle: string, nombre: number, neutre: boolean): BarreRepartition => ({
    libelle,
    nombre,
    part: Math.round((100 * nombre) / base),
    neutre,
  });
  return [
    ...st.parRang.map((n, i) => barre(`${ordinal(i + 1)} vœu`, n, false)),
    barre('Hors vœux', st.horsVoeux, true),
    barre('Sans sujet', st.sansSujet, true),
  ];
}

/**
 * « Affectation » (US-23 à US-25) : pour chaque filière de son périmètre, le responsable (ou
 * l'administrateur) saisit ou importe les moyennes, puis lance l'affectation une fois les vœux
 * clos. Les groupes passent par ordre de mérite et reçoivent leur meilleur vœu encore libre. Il
 * ajuste ensuite le résultat groupe par groupe, puis le publie : projets créés, chacun prévenu.
 * Les statistiques (taux de 1er vœu, répartition, non affectés) jugent l'équité du résultat ; les
 * étudiants sans vœux y reçoivent un sujet à la main, et le résultat s'exporte en CSV.
 * L'histogramme de répartition reprend les barres de la charte (US-67).
 */
@Component({
  selector: 'app-affectation',
  imports: [
    RouterLink,
    DatePipe,
    DecimalPipe,
    NgTemplateOutlet,
    MatButtonModule,
    MatIconModule,
    MatTabsModule,
    Etiquette,
    CarteIndicateur,
    BarreProgression,
    EnTeteCarte,
    EtatVide,
  ],
  templateUrl: './affectation.html',
  styleUrls: ['../admin/structure/structure.scss', './affectation.scss'],
})
export class Affectation implements OnInit {
  private readonly api = inject(AffectationApi);
  private readonly dialogue = inject(MatDialog);
  private readonly notification = inject(MatSnackBar);
  private readonly confirmation = inject(Confirmation);

  protected readonly ordinal = ordinal;
  protected readonly detailPremierVoeu = detailPremierVoeu;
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
  /** Groupe dont le sujet est en cours d'ajustement, et le choix fait (« aucun » : le retirer). */
  protected readonly edition = signal<number | null>(null);
  protected readonly choix = signal<string>('');
  protected readonly ajustement = signal(false);
  protected readonly publication = signal(false);
  /** Étudiant sans vœux à qui l'on choisit un sujet. */
  protected readonly editionSansVoeux = signal<number | null>(null);
  protected readonly export = signal(false);

  protected readonly repartition = computed(() => {
    const r = this.resultat();
    return r ? repartition(r) : [];
  });

  /** Plus grande barre : elle occupe toute la largeur. */
  protected readonly maxRepartition = computed(() =>
    Math.max(1, ...this.repartition().map((b) => b.nombre)),
  );

  protected readonly lignesSansSujet = computed(
    () => this.resultat()?.lignes.filter((l) => !l.sujet) ?? [],
  );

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
    return (
      !!r &&
      !r.publication &&
      r.voeuxClos &&
      r.groupesAvecVoeux > 0 &&
      r.moyennesManquantes.length === 0
    );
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
    if (!r.lancement) {
      this.executerLancement(r);
      return;
    }
    const ajustes = r.lignes.filter((l) => l.manuel).length;
    this.confirmation
      .demander({
        titre: "Relancer l'affectation",
        message:
          `Relancer l'affectation de ${r.code} remplace le résultat actuel. ` +
          'Les ex aequo seront départagés par un nouveau tirage au sort.' +
          (ajustes
            ? ` ${ajustes} ajustement${ajustes > 1 ? 's' : ''} manuel${ajustes > 1 ? 's' : ''} ` +
              `ser${ajustes > 1 ? 'ont' : 'a'} perdu${ajustes > 1 ? 's' : ''}.`
            : '') +
          ' Continuer ?',
        action: 'Relancer',
        danger: true,
      })
      .subscribe((oui) => {
        if (oui) {
          this.executerLancement(r);
        }
      });
  }

  private executerLancement(r: ResultatAffectation): void {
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

  /** Sujets proposés pour ajuster ce groupe. */
  protected compatibles(l: LigneAffectation): SujetLibre[] {
    return this.compatiblesPour(l.membres.length);
  }

  protected compatiblesPour(taille: number): SujetLibre[] {
    const r = this.resultat();
    return r ? sujetsCompatibles(r.sujetsLibres, taille, r.binomesInterdits) : [];
  }

  protected editer(l: LigneAffectation): void {
    this.editionSansVoeux.set(null);
    this.edition.set(l.groupeId);
    this.choix.set('');
  }

  protected editerSansVoeux(s: SansVoeux): void {
    this.edition.set(null);
    this.editionSansVoeux.set(s.etudiantId);
    this.choix.set('');
  }

  protected annulerEdition(): void {
    this.edition.set(null);
    this.editionSansVoeux.set(null);
  }

  /** Applique le choix : un sujet libre, ou « aucun » pour retirer le sujet du groupe. */
  protected ajuster(l: LigneAffectation): void {
    this.appliquer(
      l.membres.map((m) => m.nom),
      l.sujet,
      (filiereId, sujetId, forcer) => this.api.ajuster(filiereId, l.groupeId, sujetId, forcer),
    );
  }

  /** Donne le sujet choisi à un étudiant (ou un binôme) qui n'a classé aucun sujet. */
  protected attribuer(s: SansVoeux): void {
    this.appliquer(
      s.membres.map((m) => m.nom),
      null,
      (filiereId, sujetId, forcer) =>
        this.api.attribuer(filiereId, s.etudiantId, sujetId, forcer, false),
    );
  }

  /** Un nouveau sujet à la place du projet qui attend d'être repris (US-80) : à confirmer d'abord. */
  protected attribuerSansReprise(a: AReprendre): void {
    const nom = a.membres[0].nom;
    this.appliquer(
      [nom],
      null,
      (filiereId, sujetId, forcer) =>
        this.api.attribuer(filiereId, a.etudiantId, sujetId, forcer, true),
      this.confirmation.demander({
        titre: 'Attribuer un nouveau sujet',
        message:
          `${nom} prend un nouveau sujet : son ancien projet, « ${a.titre} » (${a.annee}), ne sera ` +
          "plus à reprendre cette année. S'il l'a réalisé en binôme, l'autre étudiant pourra " +
          'encore le reprendre.',
        action: 'Attribuer un nouveau sujet',
      }),
    );
  }

  private appliquer(
    noms: string[],
    actuel: SujetAffecte | null,
    envoyer: (
      filiereId: number,
      sujetId: number | null,
      forcer: boolean,
    ) => Observable<ResultatAffectation>,
    prealable: Observable<boolean> = of(true),
  ): void {
    const r = this.resultat();
    const choix = this.choix();
    if (!r || choix === '') {
      return;
    }
    const sujet = choix === 'aucun' ? null : (r.sujetsLibres.find((s) => s.id === +choix) ?? null);
    const groupe = noms.join(' et ');
    // Les confirmations s'enchaînent : préalable, capacité dépassée, puis affectation publiée.
    const forcer =
      sujet !== null && sujet.placesRestantes === 0 && sujet.encadrantId !== actuel?.encadrantId;
    const capacite = forcer
      ? this.confirmation.demander({
          titre: "Capacité d'encadrement atteinte",
          message:
            `${sujet.encadrant} a atteint sa capacité d'encadrement. ` +
            `Lui confier quand même « ${sujet.titre} » (${groupe}) ?`,
          action: 'Confier quand même',
        })
      : of(true);
    prealable
      .pipe(
        switchMap((oui) => (oui ? capacite : of(false))),
        switchMap((oui) =>
          oui && r.publication
            ? this.confirmation.demander({
                titre: 'Affectation publiée',
                message:
                  `L'affectation de ${r.code} est publiée : ce changement s'applique tout de suite au projet ` +
                  `de ${groupe} et sera notifié par e-mail aux étudiants et aux encadrants concernés. ` +
                  'Continuer ?',
                action: 'Appliquer le changement',
              })
            : of(oui),
        ),
      )
      .subscribe((oui) => {
        if (oui) {
          this.envoyerAjustement(r, sujet, groupe, forcer, envoyer);
        }
      });
  }

  /** Après un refus : quelqu'un d'autre a pu changer la situation depuis l'affichage. */
  private relireResultat(filiereId: number): void {
    this.api.resultat(filiereId).subscribe({
      next: (r) => {
        if (this.choisie()?.filiereId === filiereId) {
          this.resultat.set(r);
        }
      },
      // Le refus est déjà affiché : l'écran garde ce qu'il montrait.
      error: () => undefined,
    });
  }

  private envoyerAjustement(
    r: ResultatAffectation,
    sujet: SujetLibre | null,
    groupe: string,
    forcer: boolean,
    envoyer: (
      filiereId: number,
      sujetId: number | null,
      forcer: boolean,
    ) => Observable<ResultatAffectation>,
  ): void {
    this.ajustement.set(true);
    envoyer(r.filiereId, sujet?.id ?? null, forcer).subscribe({
      next: (nouveau) => {
        this.ajustement.set(false);
        this.annulerEdition();
        this.resultat.set(nouveau);
        this.charger();
        this.notification.open(
          sujet ? `« ${sujet.titre} » attribué à ${groupe}.` : `Sujet retiré à ${groupe}.`,
          'OK',
          { duration: 5000 },
        );
      },
      error: (e: unknown) => {
        this.ajustement.set(false);
        this.notification.open(messageErreurApi(e), 'Fermer', { duration: 10000 });
        this.relireResultat(r.filiereId);
      },
    });
  }

  /** Télécharge le résultat en CSV. */
  protected exporter(): void {
    const r = this.resultat();
    if (!r) {
      return;
    }
    this.export.set(true);
    this.api.exporter(r.filiereId, r.code).subscribe({
      next: (f) => {
        this.export.set(false);
        enregistrer(f);
      },
      error: (e: unknown) => {
        this.export.set(false);
        this.notification.open(messageErreurApi(e), 'Fermer', { duration: 8000 });
      },
    });
  }

  protected publier(): void {
    const r = this.resultat();
    const b = this.bilan();
    if (!r || !b) {
      return;
    }
    const sansSujet = b.nonAffectes
      ? ` ${b.nonAffectes} groupe${b.nonAffectes > 1 ? 's restent' : ' reste'} sans sujet : ` +
        `${b.nonAffectes > 1 ? 'ils en seront prévenus' : 'il en sera prévenu'} et vous pourrez ` +
        'leur attribuer un sujet ensuite.'
      : '';
    this.confirmation
      .demander({
        titre: "Publier l'affectation",
        message:
          `Publier l'affectation de ${r.code} ? ${b.affectes} projet${b.affectes > 1 ? 's' : ''} ` +
          `ser${b.affectes > 1 ? 'ont' : 'a'} créé${b.affectes > 1 ? 's' : ''} ; étudiants et ` +
          `encadrants seront prévenus par e-mail.${sansSujet} Une fois publiée, l'affectation ne ` +
          'pourra plus être relancée : seuls les ajustements groupe par groupe resteront possibles.',
        action: 'Publier',
        danger: true,
      })
      .subscribe((oui) => {
        if (oui) {
          this.executerPublication(r);
        }
      });
  }

  private executerPublication(r: ResultatAffectation): void {
    this.publication.set(true);
    this.api.publier(r.filiereId).subscribe({
      next: (nouveau) => {
        this.publication.set(false);
        this.resultat.set(nouveau);
        this.charger();
        this.notification.open(
          `Affectation de ${nouveau.code} publiée : étudiants et encadrants sont prévenus.`,
          'OK',
          { duration: 6000 },
        );
      },
      error: (e: unknown) => {
        this.publication.set(false);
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
