import { LiveAnnouncer } from '@angular/cdk/a11y';
import { BreakpointObserver } from '@angular/cdk/layout';
import { DatePipe, NgTemplateOutlet } from '@angular/common';
import {
  afterNextRender,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  Injector,
  OnInit,
  signal,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatRadioModule } from '@angular/material/radio';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { AuthService } from '../core/auth/auth.service';
import { Chargement } from '../commun/chargement';
import { Confirmation } from '../commun/confirmation';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { map } from 'rxjs';
import { Convocations } from './convocations';
import { DeplacerDialog, DonneesDeplacerDialog, NouvellePlace } from './deplacer-dialog';
import { hhmm } from './disponibilites';
import { DepotSoutenance, GrillePlanning } from './grille-planning';
import { DonneesJuresDialog, JuresDialog } from './jures-dialog';
import { DonneesPlacerDialog, PlacerDialog } from './placer-dialog';
import { DonneesPublierDialog, PublierDialog, ResultatPublierDialog } from './publier-dialog';
import { DonneesRetirerDialog, ResultatRetirerDialog, RetirerDialog } from './retirer-dialog';
import { Retraits } from './retraits';
import { DonneesRemplacerJureDialog, RemplacerJureDialog } from './remplacer-jure-dialog';
import { JuresFiliere } from './jures.api';
import { enregistrer } from '../sujets/sujets.api';
import { CAUSES, Conseil, conseils, trier } from './non-placees';
import {
  A_RECHARGER,
  Algorithme,
  ALGORITHMES,
  ChoixJure,
  DemandePlacement,
  MembreVue,
  NonPlaceeVue,
  PlanningApi,
  PlanningFiliere,
  Plannings,
  PlanningVue,
  Qualite,
  RoleRemplacable,
  ROLES_JURY,
  SoutenanceVue,
} from './planning.api';

/** Durée maximale d'un calcul de Timefold, réglée côté serveur (H-20). */
export const LIMITE_SECONDES = 25;
/** Intervalle de rafraîchissement quand un autre calcul est en cours. */
export const ATTENTE_MS = 2000;
/**
 * Écart du total des pénalités après un déplacement (US-44), plus c'est bas, mieux c'est : une
 * version affichée et une version lue par les lecteurs d'écran. null si le planning n'avait pas de
 * pénalités avant (généré avant l'US-42).
 */
export function ecartPenalites(
  avant: Qualite | null,
  apres: Qualite | null,
  soutenanceEnPlus = false,
): { affiche: string; lu: string } | null {
  if (!avant || !apres) {
    return null;
  }
  if (soutenanceEnPlus) {
    // Les deux plannings n'ont pas le même nombre de soutenances : « mieux » n'aurait pas de sens (US-77).
    return {
      affiche: `Pénalités : total ${avant.total} → ${apres.total} (une soutenance de plus).`,
      lu: `Pénalités : total passé de ${avant.total} à ${apres.total}, avec une soutenance de plus.`,
    };
  }
  if (avant.total === apres.total) {
    return {
      affiche: `Pénalités : total ${avant.total} → ${apres.total} (inchangé).`,
      lu: `Pénalités inchangées : total ${apres.total}.`,
    };
  }
  const mot = apres.total < avant.total ? 'mieux' : 'moins bien';
  return {
    affiche: `Pénalités : total ${avant.total} → ${apres.total} (${mot}).`,
    lu: `Pénalités : total passé de ${avant.total} à ${apres.total}, ${mot}.`,
  };
}

/**
 * Texte du signal « à régénérer » (US-75, US-76), selon le nombre de membres du jury sortis de la
 * liste des jurés autorisés actifs (encadrants exclus) ; null s'il n'y a rien à signaler.
 */
export function signalRegenerer(p: PlanningVue): string | null {
  if (p.horsListe === 1) {
    return (
      "1 membre du jury n'est plus dans la liste des jurés autorisés actifs : remplacez-le ou " +
      'générez à nouveau.'
    );
  }
  if (p.horsListe > 1) {
    return (
      `${p.horsListe} membres du jury ne sont plus dans la liste des jurés autorisés actifs : ` +
      'remplacez-les ou générez à nouveau.'
    );
  }
  if (p.aRegenerer) {
    return (
      "La liste a changé depuis la génération ; aucun membre du brouillon n'en est sorti. Générer " +
      'à nouveau pourrait tenir compte des nouveaux jurés.'
    );
  }
  return null;
}

/**
 * « 3 ajustements faits à la main (2 déplacements, 1 changement de jury) » : le détail n'est donné
 * que s'il y a plusieurs sortes (US-76, US-77).
 */
export function resumeAjustements(p: PlanningVue): string {
  const n = p.ajustements;
  const d = p.deplacements;
  const pl = p.placements;
  const j = n - d - pl;
  const sortes = [
    { n: d, texte: `${d} déplacement${d > 1 ? 's' : ''}` },
    { n: pl, texte: `${pl} placement${pl > 1 ? 's' : ''}` },
    { n: j, texte: `${j} changement${j > 1 ? 's' : ''} de jury` },
  ].filter((x) => x.n > 0);
  if (sortes.length === 1) {
    return `${sortes[0].texte} fait${sortes[0].n > 1 ? 's' : ''} à la main`;
  }
  return `${n} ajustements faits à la main (${sortes.map((x) => x.texte).join(', ')})`;
}

/** Largeur à partir de laquelle la grille de glisser-déposer s'affiche (US-44). */
export const LARGEUR_GRILLE = '(min-width: 960px)';
/**
 * Largeur sous laquelle les soutenances s'affichent en cartes et non en tableau (US-76) : le jury et
 * ses boutons « Remplacer » restent visibles à 360 px sans défilement horizontal.
 */
export const LARGEUR_ETROITE = '(max-width: 599.98px)';

/**
 * « Planning des soutenances » (US-41) : le responsable de filière, ou l'administrateur, génère le
 * planning de chaque filière. Le résultat est un brouillon, publié au sprint 7 ; les soutenances non
 * placées sont listées avec la contrainte qui bloque.
 *
 * US-42 : au choix l'algorithme glouton (immédiat) ou Timefold (25 s au plus), avec une barre
 * d'avancement et le temps écoulé. Le début et la fin sont annoncés aux lecteurs d'écran, pas chaque
 * seconde. Un seul calcul à la fois pour tout l'INSTA : si un autre est en cours, ou si le
 * responsable revient sur la page pendant le sien, la page se rafraîchit toutes les 2 s jusqu'à la
 * fin.
 *
 * US-75 : le bouton « Jurés autorisés » ouvre la liste des jurés de la filière ; tant qu'elle n'est
 * pas enregistrée, la génération est refusée, et un brouillon généré avant un changement de la
 * liste est signalé « à régénérer ».
 *
 * US-43 : chaque soutenance non placée affiche sa cause en texte, le constat établi après le calcul
 * et « que faire », avec un lien seulement vers une page à laquelle l'utilisateur a droit.
 *
 * US-44 : une soutenance d'un brouillon se déplace par glisser-déposer dans la grille (à partir de
 * 960 px) ou par le bouton « Déplacer » de la liste (partout, au clavier). Le jury est conservé et le
 * serveur refuse ce qui viole une contrainte dure (H-23, à confirmer) ; un planning changé ailleurs
 * entre-temps est relu.
 *
 * US-76 : le bouton « Remplacer » de chaque membre du jury, sauf l'encadrant qui siège d'office,
 * ouvre la liste des jurés proposés par le serveur ; un autre membre du même jury échange son rôle
 * (H-24, à confirmer). Les membres sortis de la liste des jurés autorisés actifs sont signalés.
 *
 * US-45 : le bouton « Publier » ouvre la vérification du brouillon avec les données du moment ; la
 * publication fige le planning (H-26, à confirmer). Un planning publié ne propose plus ni
 * génération ni ajustement, et la page dit qui l'a publié et quand.
 *
 * US-79 : « Retirer la publication » ramène le planning au brouillon pour corriger un imprévu, avant
 * le début de la première soutenance (H-28, à confirmer). Le dialogue demande un motif interne et dit
 * qui recevra l'avis automatique ; l'historique des retraits reste sous le planning.
 */
@Component({
  selector: 'app-planning',
  imports: [
    DatePipe,
    NgTemplateOutlet,
    FormsModule,
    MatButtonModule,
    MatIconModule,
    MatProgressBarModule,
    MatRadioModule,
    RouterLink,
    Chargement,
    GrillePlanning,
    EnTeteCarte,
    EtatVide,
    Convocations,
    Retraits,
  ],
  templateUrl: './planning.html',
  styleUrls: ['../admin/structure/structure.scss', './planning.scss'],
})
export class Planning implements OnInit {
  private readonly api = inject(PlanningApi);
  private readonly confirmation = inject(Confirmation);
  private readonly notification = inject(MatSnackBar);
  private readonly annonceur = inject(LiveAnnouncer);
  private readonly dialogue = inject(MatDialog);
  private readonly estAdmin = inject(AuthService).aLeRole('ADMINISTRATEUR');
  private readonly hote = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly injecteur = inject(Injector);
  private chrono: ReturnType<typeof setInterval> | undefined;
  private attente: ReturnType<typeof setTimeout> | undefined;

  protected readonly vue = signal<Plannings | null>(null);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);
  /** Filière dont le planning est en cours de calcul. */
  protected readonly enCours = signal<number | null>(null);
  /** Refus du serveur, par filière. */
  protected readonly refus = signal<Record<number, string>>({});
  protected readonly roles = ROLES_JURY;
  protected readonly algorithmes = ALGORITHMES;
  protected readonly hhmm = hhmm;
  protected readonly causes = CAUSES;
  protected readonly trier = trier;
  protected readonly limite = LIMITE_SECONDES;
  protected readonly signalRegenerer = signalRegenerer;
  protected readonly resumeAjustements = resumeAjustements;
  protected readonly algorithme = signal<Algorithme>('TIMEFOLD');
  /** Algorithme du calcul lancé depuis cette page. */
  protected readonly algorithmeEnCours = signal<Algorithme>('TIMEFOLD');
  /** Secondes écoulées depuis le lancement du calcul. */
  protected readonly ecoule = signal(0);
  /** Filière dont un ajustement (déplacement, changement de jury) est en cours d'envoi. */
  protected readonly deplacement = signal<number | null>(null);
  /** Filière dont le PDF est en cours de création (US-46). */
  protected readonly exportPdf = signal<number | null>(null);
  /** L'écran est assez large pour la grille de glisser-déposer (US-44). */
  private readonly ecrans = inject(BreakpointObserver);
  protected readonly large = toSignal(
    this.ecrans.observe(LARGEUR_GRILLE).pipe(map((r) => r.matches)),
    { initialValue: false },
  );
  /** Écran étroit : une carte par soutenance (US-76). */
  protected readonly etroit = toSignal(
    this.ecrans.observe(LARGEUR_ETROITE).pipe(map((r) => r.matches)),
    { initialValue: false },
  );

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      clearInterval(this.chrono);
      clearTimeout(this.attente);
    });
  }

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.lister();
  }

  /** Un calcul est en cours ailleurs (autre filière, autre personne ou avant un retour sur la page). */
  protected calculAilleurs(): boolean {
    return this.enCours() === null && (this.vue()?.calculEnCours ?? false);
  }

  /** Durée lisible : « 3 ms », « 12,4 s ». */
  protected duree(ms: number): string {
    return ms < 1000
      ? `${ms} ms`
      : `${(ms / 1000).toLocaleString('fr', { maximumFractionDigits: 1 })} s`;
  }

  /** « Que faire » pour une soutenance non placée de la filière (US-43). */
  protected conseils(n: NonPlaceeVue, f: PlanningFiliere): Conseil[] {
    return conseils(n, f.code, this.estAdmin);
  }

  protected avancement(): number {
    return Math.min(100, (this.ecoule() / LIMITE_SECONDES) * 100);
  }

  /** apres : appelé une fois la nouvelle vue affichée (retour du focus, US-44). */
  private lister(apres?: () => void): void {
    this.api.lister().subscribe({
      next: (v) => {
        this.vue.set(v);
        this.chargement.set(false);
        apres?.();
        clearTimeout(this.attente);
        if (v.calculEnCours && this.enCours() === null) {
          this.attente = setTimeout(() => this.lister(), ATTENTE_MS);
        }
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  /** Ce qui manque pour générer, en toutes lettres ; null si tout est prêt. */
  protected manque(f: PlanningFiliere): string | null {
    if (f.creneaux === 0) {
      return "Définissez d'abord la période des soutenances : cette filière n'a encore aucun créneau.";
    }
    if (f.projets === 0) {
      return "Cette filière n'a aucun projet à soutenir cette année.";
    }
    if (this.vue()?.sallesActives === 0) {
      return "Aucune salle n'est active : l'administrateur doit en ajouter ou en réactiver une.";
    }
    return null;
  }

  /** Ouvre la liste des jurés autorisés de la filière, puis relit les plannings si elle change. */
  protected choisirJures(f: PlanningFiliere): void {
    const data: DonneesJuresDialog = { filiereId: f.filiereId, code: f.code };
    this.dialogue
      .open(JuresDialog, { data, maxWidth: '680px', width: '95vw' })
      .afterClosed()
      .subscribe((maj: JuresFiliere | undefined) => {
        if (maj) {
          const n = maj.jures.filter((j) => j.autorise).length;
          this.notification.open(
            `Liste des jurés autorisés de ${maj.code} enregistrée : ${n} juré${n > 1 ? 's' : ''}.`,
            'Fermer',
            { duration: 5000 },
          );
          this.refus.update(({ [f.filiereId]: _, ...autres }) => autres);
          this.lister();
        }
      });
  }

  protected generer(f: PlanningFiliere): void {
    if (!f.planning) {
      this.lancer(f, false);
      return;
    }
    const n = f.planning.soutenances.length;
    const a = f.planning.ajustements;
    const perdus =
      a === 0
        ? ''
        : a === 1
          ? " L'ajustement fait à la main sera perdu."
          : ` Les ${a} ajustements faits à la main seront perdus.`;
    this.confirmation
      .demander({
        titre: 'Générer à nouveau',
        message:
          `Le planning brouillon actuel de ${f.code} (${n} soutenance${n > 1 ? 's' : ''} placée` +
          `${n > 1 ? 's' : ''}) sera remplacé par un nouveau calcul.${perdus} Continuer ?`,
        action: 'Générer à nouveau',
      })
      .subscribe((oui) => {
        if (oui) {
          this.lancer(f, true);
        }
      });
  }

  private lancer(f: PlanningFiliere, remplacer: boolean): void {
    const algorithme = this.algorithme();
    this.enCours.set(f.filiereId);
    this.algorithmeEnCours.set(algorithme);
    this.ecoule.set(0);
    const debut = Date.now();
    this.chrono = setInterval(() => this.ecoule.set(Math.floor((Date.now() - debut) / 1000)), 1000);
    this.annonceur.announce(
      algorithme === 'TIMEFOLD'
        ? `Calcul du planning de ${f.code} lancé avec Timefold : ${LIMITE_SECONDES} secondes au plus.`
        : `Calcul du planning de ${f.code} lancé avec l'algorithme glouton.`,
    );
    this.refus.update(({ [f.filiereId]: _, ...autres }) => autres);
    this.api.generer(f.filiereId, algorithme, remplacer).subscribe({
      next: (maj) => {
        this.terminer();
        const p = maj.planning!;
        this.notification.open(
          `Planning de ${maj.code} généré : ${p.soutenances.length} soutenance(s) placée(s), ` +
            `${p.nonPlacees.length} non placée(s).`,
          'Fermer',
          { duration: 6000 },
        );
        this.remplacer(maj);
      },
      error: (e: unknown) => {
        this.terminer();
        this.refus.update((r) => ({ ...r, [f.filiereId]: messageErreurApi(e) }));
      },
    });
  }

  private terminer(): void {
    clearInterval(this.chrono);
    this.enCours.set(null);
  }

  /**
   * Seul un brouillon s'ajuste (H-23) ; jamais pendant un calcul. Pendant l'envoi d'un déplacement,
   * les boutons restent affichés (désactivés mais focalisables) pour que le focus ne se perde pas.
   */
  protected ajustable(p: PlanningVue): boolean {
    return (
      p.publication === null &&
      p.soutenances.every((s) => s.statut === 'BROUILLON') &&
      this.enCours() === null &&
      !this.calculAilleurs()
    );
  }

  /** Ouvre le dialogue « Déplacer », l'équivalent au clavier du glisser-déposer (US-44). */
  protected ouvrirDeplacement(f: PlanningFiliere, s: SoutenanceVue): void {
    if (this.deplacement() !== null) {
      return;
    }
    const data: DonneesDeplacerDialog = { planningId: f.planning!.id, code: f.code, soutenance: s };
    this.dialogue
      .open(DeplacerDialog, { data, maxWidth: '640px', width: '95vw' })
      .afterClosed()
      .subscribe((place: NouvellePlace | undefined) => {
        if (place) {
          this.deplacer(f, s, place, true);
        }
      });
  }

  /** Dépôt dans la grille : le serveur tranche, même si l'état des cases n'était pas encore connu. */
  protected deposer(f: PlanningFiliere, d: DepotSoutenance): void {
    this.deplacer(f, d.soutenance, d, false);
  }

  /** clavier : déplacement demandé par le dialogue ; le focus revient alors sur « Déplacer ». */
  private deplacer(
    f: PlanningFiliere,
    s: SoutenanceVue,
    place: NouvellePlace,
    clavier: boolean,
  ): void {
    const p = f.planning!;
    if (place.creneauId === s.creneauId && place.salleId === s.salleId) {
      return;
    }
    this.deplacement.set(f.filiereId);
    this.refus.update(({ [f.filiereId]: _, ...autres }) => autres);
    this.api.deplacer(p.id, s.id, place.creneauId, place.salleId, p.version).subscribe({
      next: (maj) => {
        this.deplacement.set(null);
        const apres = maj.planning?.soutenances.find((x) => x.id === s.id);
        const texte = apres
          ? `« ${s.projet.sujet} » déplacée au ${this.quand(apres)}, ${apres.salle}.`
          : `« ${s.projet.sujet} » déplacée.`;
        const ecart = ecartPenalites(p.qualite, maj.planning?.qualite ?? null);
        this.notification.open(texte + (ecart ? ` ${ecart.affiche}` : ''), 'Fermer', {
          duration: 6000,
        });
        this.annonceur.announce(texte + (ecart ? ` ${ecart.lu}` : ''));
        this.remplacer(maj);
        if (clavier) {
          this.focaliser(f.filiereId, `button[data-soutenance="${s.id}"]`);
        }
      },
      error: (e: unknown) =>
        this.refuser(
          f,
          e,
          'Déplacement refusé',
          clavier ? `button[data-soutenance="${s.id}"]` : null,
        ),
    });
  }

  /** Ouvre le dialogue « Placer une soutenance » pour cette soutenance non placée (US-77). */
  protected ouvrirPlacement(f: PlanningFiliere, n: NonPlaceeVue): void {
    if (this.deplacement() !== null) {
      return;
    }
    const data: DonneesPlacerDialog = { planningId: f.planning!.id, code: f.code, nonPlacee: n };
    this.dialogue
      .open(PlacerDialog, { data, maxWidth: '680px', width: '95vw' })
      .afterClosed()
      .subscribe((demande: DemandePlacement | undefined) => {
        if (demande) {
          this.placer(f, n, demande);
        }
      });
  }

  /**
   * Placement demandé par le dialogue. Après un succès, le focus va sur « Déplacer » de la
   * soutenance placée ; après un refus, il revient sur « Placer à la main ».
   */
  private placer(f: PlanningFiliere, n: NonPlaceeVue, demande: DemandePlacement): void {
    const p = f.planning!;
    const bouton = `button[data-placer="${n.projetId}"]`;
    this.deplacement.set(f.filiereId);
    this.refus.update(({ [f.filiereId]: _, ...autres }) => autres);
    this.api.placer(p.id, n.projetId, demande, p.version).subscribe({
      next: (maj) => {
        this.deplacement.set(null);
        const placee = maj.planning?.soutenances.find(
          (x) =>
            x.creneauId === demande.creneauId &&
            x.salleId === demande.salleId &&
            x.projet.sujet === n.projet.sujet,
        );
        const texte = placee
          ? `« ${n.projet.sujet} » placée au ${this.quand(placee)}, ${placee.salle}.`
          : `« ${n.projet.sujet} » placée.`;
        const ecart = ecartPenalites(p.qualite, maj.planning?.qualite ?? null, true);
        this.notification.open(texte + (ecart ? ` ${ecart.affiche}` : ''), 'Fermer', {
          duration: 6000,
        });
        this.annonceur.announce(texte + (ecart ? ` ${ecart.lu}` : ''));
        this.remplacer(maj);
        this.focaliser(f.filiereId, placee ? `button[data-soutenance="${placee.id}"]` : bouton);
      },
      error: (e: unknown) => this.refuser(f, e, 'Placement refusé', bouton),
    });
  }

  /** « 1 soutenance non placée ne figure pas dans le PDF. » (US-46) */
  protected horsPdf(n: number): string {
    return n > 1
      ? `${n} soutenances non placées ne figurent pas dans le PDF.`
      : `${n} soutenance non placée ne figure pas dans le PDF.`;
  }

  /** US-46 : télécharge le planning publié en PDF ; un refus s'affiche sous la filière. */
  protected exporterPdf(f: PlanningFiliere): void {
    if (this.exportPdf() !== null) {
      return;
    }
    const p = f.planning!;
    this.exportPdf.set(f.filiereId);
    this.refus.update(({ [f.filiereId]: _, ...autres }) => autres);
    this.api.pdf(p.id, f.code).subscribe({
      next: (fichier) => {
        this.exportPdf.set(null);
        enregistrer(fichier);
        this.annonceur.announce(`PDF du planning de ${f.code} téléchargé.`, 'polite');
      },
      error: (e: unknown) => {
        this.exportPdf.set(null);
        this.refuser(f, e, 'Export en PDF impossible', `button[data-pdf="${f.filiereId}"]`);
      },
    });
  }

  /** Ouvre la vérification avant publication (US-45). */
  protected ouvrirPublication(f: PlanningFiliere): void {
    if (this.deplacement() !== null) {
      return;
    }
    const data: DonneesPublierDialog = { planningId: f.planning!.id, code: f.code };
    this.dialogue
      .open(PublierDialog, { data, maxWidth: '680px', width: '95vw' })
      .afterClosed()
      .subscribe((r: ResultatPublierDialog | undefined) => {
        if (r?.action === 'aller') {
          // Le bouton « Déplacer » de la soutenance mène à ses autres boutons, « Remplacer » compris.
          this.focaliser(f.filiereId, `button[data-soutenance="${r.soutenanceId}"]`);
        } else if (r?.action === 'publier') {
          this.publier(f, r.version, r.nonPlaceesConfirmees);
        }
      });
  }

  /**
   * Publication confirmée dans le dialogue. Après un succès, le focus va sur la mention de la
   * publication ; après un refus, il revient sur « Publier ».
   */
  private publier(f: PlanningFiliere, version: number, nonPlaceesConfirmees: number[]): void {
    const p = f.planning!;
    this.deplacement.set(f.filiereId);
    this.refus.update(({ [f.filiereId]: _, ...autres }) => autres);
    this.api.publier(p.id, version, nonPlaceesConfirmees).subscribe({
      next: (maj) => {
        this.deplacement.set(null);
        const n = maj.planning?.soutenances.length ?? 0;
        const m = maj.planning?.nonPlacees.length ?? 0;
        const texte =
          `Planning de ${maj.code} publié : ${n} soutenance${n > 1 ? 's' : ''} planifiée${n > 1 ? 's' : ''}` +
          (m > 0 ? `, ${m} non planifiée${m > 1 ? 's' : ''}.` : '.');
        this.notification.open(texte, 'Fermer', { duration: 6000 });
        this.annonceur.announce(texte);
        this.remplacer(maj);
        this.focaliser(f.filiereId, `#publication-${f.filiereId}`);
      },
      error: (e: unknown) =>
        this.refuser(f, e, 'Publication refusée', `button[data-publier="${f.filiereId}"]`),
    });
  }

  /** Ouvre « Retirer la publication » (US-79) : le focus part sur « Annuler ». */
  protected ouvrirRetrait(f: PlanningFiliere): void {
    if (this.deplacement() !== null) {
      return;
    }
    const data: DonneesRetirerDialog = { planningId: f.planning!.id, code: f.code };
    this.dialogue
      .open(RetirerDialog, { data, maxWidth: '640px', width: '95vw', autoFocus: '.annuler' })
      .afterClosed()
      .subscribe((r: ResultatRetirerDialog | undefined) => {
        if (r) {
          this.retirer(f, r.version, r.motif);
        }
      });
  }

  /**
   * Retrait confirmé. Après un succès, le focus va sur « Publier », qui réapparaît ; après un refus,
   * il revient sur « Retirer la publication ».
   */
  private retirer(f: PlanningFiliere, version: number, motif: string): void {
    const p = f.planning!;
    this.deplacement.set(f.filiereId);
    this.refus.update(({ [f.filiereId]: _, ...autres }) => autres);
    this.api.retirerPublication(p.id, version, motif).subscribe({
      next: (maj) => {
        this.deplacement.set(null);
        const texte = `Publication du planning de ${maj.code} retirée : il est de nouveau un brouillon.`;
        this.notification.open(texte, 'Fermer', { duration: 6000 });
        this.annonceur.announce(texte);
        this.remplacer(maj);
        this.focaliser(f.filiereId, `button[data-publier="${f.filiereId}"]`);
      },
      error: (e: unknown) =>
        this.refuser(f, e, 'Retrait refusé', `button[data-retirer="${f.filiereId}"]`),
    });
  }

  /** Le jury d'une soutenance, typé pour le gabarit commun au tableau et aux cartes. */
  protected membres(s: SoutenanceVue): MembreVue[] {
    return s.jury;
  }

  /** Les membres qui se remplacent : tous sauf l'encadrant, qui siège d'office (US-76). */
  protected remplacable(m: MembreVue): m is MembreVue & { role: RoleRemplacable } {
    return m.role !== 'ENCADRANT';
  }

  /** Ouvre le dialogue « Remplacer » pour ce rôle du jury (US-76). */
  protected ouvrirRemplacement(f: PlanningFiliere, s: SoutenanceVue, role: RoleRemplacable): void {
    if (this.deplacement() !== null) {
      return;
    }
    const data: DonneesRemplacerJureDialog = {
      planningId: f.planning!.id,
      code: f.code,
      soutenance: s,
      role,
    };
    this.dialogue
      .open(RemplacerJureDialog, { data, maxWidth: '640px', width: '95vw' })
      .afterClosed()
      .subscribe((choisi: ChoixJure | undefined) => {
        if (choisi) {
          this.remplacerMembre(f, s, role, choisi);
        }
      });
  }

  /** Remplacement ou échange demandé par le dialogue ; le focus revient sur « Remplacer ». */
  private remplacerMembre(
    f: PlanningFiliere,
    s: SoutenanceVue,
    role: RoleRemplacable,
    choisi: ChoixJure,
  ): void {
    const p = f.planning!;
    const bouton = `button[data-membre="${s.id}-${role}"]`;
    const actuel = s.jury.find((m) => m.role === role)?.nom ?? '';
    const libelle = ROLES_JURY[role].toLowerCase();
    this.deplacement.set(f.filiereId);
    this.refus.update(({ [f.filiereId]: _, ...autres }) => autres);
    this.api.changerMembre(p.id, s.id, role, choisi.utilisateurId, p.version).subscribe({
      next: (maj) => {
        this.deplacement.set(null);
        const texte = choisi.echange
          ? `Jury de « ${s.projet.sujet} » : ${choisi.nom} devient ${libelle} et ${actuel} ` +
            `${ROLES_JURY[choisi.echange].toLowerCase()}.`
          : `Jury de « ${s.projet.sujet} » : ${choisi.nom} remplace ${actuel} comme ${libelle}.`;
        const ecart = ecartPenalites(p.qualite, maj.planning?.qualite ?? null);
        this.notification.open(texte + (ecart ? ` ${ecart.affiche}` : ''), 'Fermer', {
          duration: 6000,
        });
        this.annonceur.announce(texte + (ecart ? ` ${ecart.lu}` : ''));
        this.remplacer(maj);
        this.focaliser(f.filiereId, bouton);
      },
      error: (e: unknown) =>
        this.refuser(f, e, choisi.echange ? 'Échange refusé' : 'Remplacement refusé', bouton),
    });
  }

  /**
   * Refus d'un ajustement : un planning changé ailleurs est relu ; sinon la raison s'affiche dans
   * la filière, précédée de « Déplacement refusé », « Remplacement refusé »… si le serveur ne l'a
   * pas déjà dit. focus : le bouton à refocaliser (ajustement demandé au clavier), sinon null.
   */
  private refuser(f: PlanningFiliere, e: unknown, prefixe: string, focus: string | null): void {
    this.deplacement.set(null);
    const message = messageErreurApi(e);
    if (message.endsWith(A_RECHARGER)) {
      this.notification.open(message, 'Fermer', { duration: 8000 });
      this.annonceur.announce(message, 'assertive');
      this.lister(focus ? () => this.focaliser(f.filiereId, focus) : undefined);
      return;
    }
    const texte = message.startsWith(prefixe) ? message : `${prefixe}. ${message}`;
    this.refus.update((r) => ({ ...r, [f.filiereId]: texte }));
    if (focus) {
      this.focaliser(f.filiereId, focus);
    }
  }

  /**
   * Après le rendu, met le focus sur le bouton qui a lancé l'ajustement, même si sa ligne a changé
   * de place ; sur le titre de la filière s'il n'est plus là.
   */
  private focaliser(filiereId: number, selecteur: string): void {
    afterNextRender(
      () => {
        const racine = this.hote.nativeElement;
        const bouton = racine.querySelector<HTMLElement>(selecteur);
        if (bouton) {
          bouton.focus();
          return;
        }
        const titre = racine.querySelector<HTMLElement>(`#titre-${filiereId}`);
        titre?.setAttribute('tabindex', '-1');
        titre?.focus();
      },
      { injector: this.injecteur },
    );
  }

  private quand(s: SoutenanceVue): string {
    const jour = new Date(`${s.date}T00:00:00`).toLocaleDateString('fr', {
      weekday: 'long',
      day: 'numeric',
      month: 'long',
    });
    return `${jour} à ${hhmm(s.heureDebut)}`;
  }

  private remplacer(maj: PlanningFiliere): void {
    this.vue.update((v) =>
      v ? { ...v, filieres: v.filieres.map((x) => (x.filiereId === maj.filiereId ? maj : x)) } : v,
    );
  }
}
