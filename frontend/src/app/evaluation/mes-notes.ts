import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  input,
  numberAttribute,
  OnInit,
  signal,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { EtatVide } from '../commun/etat-vide';
import { hhmm } from '../soutenances/disponibilites';
import { ROLES_JURY } from '../soutenances/planning.api';
import { CritereNote, FicheNotes, MesNotesApi } from './mes-notes.api';

/** La note saisie, avec une virgule ou un point ; null si la case est vide, undefined si elle est fausse. */
export function lireNote(saisie: string): number | null | undefined {
  const texte = saisie.trim();
  if (texte === '') {
    return null;
  }
  if (!/^\d{1,2}([.,]\d{1,2})?$/.test(texte)) {
    return undefined;
  }
  const note = Number(texte.replace(',', '.'));
  return note <= 20 && Number.isInteger(note * 4) ? note : undefined;
}

const ecrire = (note: number | null) => (note === null ? '' : String(note).replace('.', ','));

/**
 * « Mes notes » (US-50) : un membre du jury note chaque critère de la grille, dès l'heure de début de
 * la soutenance. Il peut enregistrer des notes partielles ; une case vide n'est jamais un zéro. Après
 * la validation des notes (US-52), la page passe en lecture seule.
 */
@Component({
  selector: 'app-mes-notes',
  imports: [
    DatePipe,
    DecimalPipe,
    RouterLink,
    MatButtonModule,
    MatIconModule,
    Chargement,
    EtatVide,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './mes-notes.html',
  styleUrls: ['../admin/structure/structure.scss', './mes-notes.scss'],
})
export class MesNotes implements OnInit {
  private readonly api = inject(MesNotesApi);
  private readonly notification = inject(MatSnackBar);
  private readonly injector = inject(Injector);
  private readonly hote = inject<ElementRef<HTMLElement>>(ElementRef);

  /** Vient de l'adresse de la page. */
  readonly soutenanceId = input.required({ transform: numberAttribute });

  protected readonly fiche = signal<FicheNotes | null>(null);
  protected readonly chargement = signal(false);
  protected readonly envoi = signal(false);
  protected readonly erreur = signal<string | null>(null);
  /** La fiche affichée n'est plus à jour : il faut la recharger. */
  protected readonly perimee = signal(false);
  /** Le texte de chaque case, par critère, et les critères dont l'erreur peut s'afficher. */
  protected readonly saisies = signal<Record<number, string>>({});
  private readonly quittees = signal<ReadonlySet<number>>(new Set());

  protected readonly changees = computed(() =>
    (this.fiche()?.criteres ?? []).filter((c) => this.note(c) !== c.note),
  );
  protected readonly avancement = computed(() => {
    const criteres = this.fiche()?.criteres ?? [];
    const notes = criteres.filter((c) => typeof this.note(c) === 'number').length;
    const s = notes > 1 ? 's' : '';
    return `${notes} critère${s} noté${s} sur ${criteres.length}`;
  });
  protected readonly complet = computed(() =>
    (this.fiche()?.criteres ?? []).every((c) => typeof this.note(c) === 'number'),
  );
  protected readonly hhmm = hhmm;
  protected readonly roles = ROLES_JURY;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.lire(this.soutenanceId()).subscribe({
      next: (f) => {
        this.chargement.set(false);
        this.afficher(f);
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        this.signaler(e);
      },
    });
  }

  /** Après un conflit : les notes enregistrées ailleurs remplacent la saisie. */
  protected recharger(): void {
    this.charger();
    this.focaliser('h1');
  }

  protected saisir(c: CritereNote, texte: string): void {
    this.saisies.update((s) => ({ ...s, [c.id]: texte }));
  }

  protected quitter(c: CritereNote): void {
    this.quittees.update((q) => new Set(q).add(c.id));
  }

  /** L'erreur attend que la case soit quittée : « 1 » puis « 12 » n'en montre aucune. */
  protected fausse(c: CritereNote): boolean {
    return this.quittees().has(c.id) && this.note(c) === undefined;
  }

  protected annuler(f: FicheNotes): void {
    this.afficher(f);
    this.focaliser('input');
  }

  protected enregistrer(f: FicheNotes): void {
    if (this.envoi()) {
      return;
    }
    this.quittees.set(new Set(f.criteres.map((c) => c.id)));
    const premiereFausse = f.criteres.find((c) => this.note(c) === undefined);
    if (premiereFausse) {
      this.focaliser(`#note-${premiereFausse.id}`);
      return;
    }
    this.envoi.set(true);
    this.erreur.set(null);
    const notes = this.changees().map((c) => ({
      critereId: c.id,
      valeur: this.note(c) ?? null,
      precedente: c.note,
    }));
    this.api.enregistrer(f.soutenanceId, f.versionGrille, notes).subscribe({
      next: (maj) => {
        this.envoi.set(false);
        this.afficher(maj);
        this.notification.open(`Notes enregistrées : ${this.avancement()}.`, 'OK', {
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

  private note(c: CritereNote): number | null | undefined {
    return lireNote(this.saisies()[c.id] ?? '');
  }

  private afficher(f: FicheNotes): void {
    this.fiche.set(f);
    this.saisies.set(Object.fromEntries(f.criteres.map((c) => [c.id, ecrire(c.note)])));
    this.quittees.set(new Set());
    this.erreur.set(null);
    this.perimee.set(false);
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
