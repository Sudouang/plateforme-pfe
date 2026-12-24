import { LiveAnnouncer } from '@angular/cdk/a11y';
import { Component, computed, inject, input, OnInit, output, signal } from '@angular/core';
import { MatAutocompleteModule, MatAutocompleteTrigger } from '@angular/material/autocomplete';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { messageErreurApi } from '../admin/messages';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { Profil, ProfilApi } from './profil.api';

/** Garde-fou repris du backend (SpecialitesService.NOMBRE_MAX). */
export const SPECIALITES_MAX = 10;

/** Minuscules, sans accents ni espaces en trop, comme Textes.normaliser côté backend. */
export function cleSpecialite(texte: string): string {
  return propre(texte).normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
}

function propre(texte: string): string {
  return texte.trim().split(/\s+/).filter(Boolean).join(' ');
}

/**
 * « Mes spécialités » (US-74) : un enseignant ou un responsable saisit librement ses
 * spécialités, ou choisit un domaine déjà utilisé par les sujets. Le planning (US-42) s'en
 * servira pour proposer des jurys proches du sujet (H-19, à confirmer auprès de l'INSTA).
 */
@Component({
  selector: 'app-mes-specialites',
  imports: [
    MatAutocompleteModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    EnTeteCarte,
  ],
  templateUrl: './mes-specialites.html',
  styleUrls: ['../admin/structure/structure.scss', './profil.scss', './mes-specialites.scss'],
})
export class MesSpecialites implements OnInit {
  private readonly api = inject(ProfilApi);
  private readonly annonces = inject(LiveAnnouncer);

  readonly initiales = input.required<string[]>();
  readonly enregistrees = output<Profil>();

  protected readonly max = SPECIALITES_MAX;
  protected readonly liste = signal<string[]>([]);
  protected readonly saisie = signal('');
  protected readonly domaines = signal<string[]>([]);
  protected readonly erreur = signal<string | null>(null);
  protected readonly envoi = signal(false);
  protected readonly enregistre = signal(false);

  protected readonly pleine = computed(() => this.liste().length >= SPECIALITES_MAX);
  protected readonly modifiee = computed(
    () => this.liste().join('\n') !== this.initiales().join('\n'),
  );
  /** Domaines qui contiennent la saisie et ne sont pas déjà dans la liste. */
  protected readonly suggestions = computed(() => {
    const deja = new Set(this.liste().map(cleSpecialite));
    const cherche = cleSpecialite(this.saisie());
    return this.domaines()
      .filter((d) => !deja.has(cleSpecialite(d)) && cleSpecialite(d).includes(cherche))
      .slice(0, 8);
  });

  ngOnInit(): void {
    this.liste.set([...this.initiales()]);
    // Sans suggestions, la saisie libre reste possible : l'échec n'est pas signalé.
    this.api.suggestions().subscribe({ next: (d) => this.domaines.set(d), error: () => undefined });
  }

  protected entree(evenement: Event, declencheur: MatAutocompleteTrigger): void {
    evenement.preventDefault();
    // Une option active est ajoutée par (optionSelected) : ne pas l'ajouter deux fois.
    if (!declencheur.activeOption) {
      this.ajouter();
    }
  }

  protected choisir(domaine: string): void {
    this.saisie.set(domaine);
    this.ajouter();
  }

  protected ajouter(): void {
    const valeur = propre(this.saisie());
    this.enregistre.set(false);
    if (!valeur) {
      return;
    }
    if (this.liste().some((s) => cleSpecialite(s) === cleSpecialite(valeur))) {
      this.erreur.set(`« ${valeur} » est déjà dans la liste.`);
      return;
    }
    if (this.pleine()) {
      this.erreur.set(`Vous pouvez saisir ${SPECIALITES_MAX} spécialités au plus.`);
      return;
    }
    this.erreur.set(null);
    this.liste.update((l) => [...l, valeur]);
    this.saisie.set('');
    this.annonces.announce(`${valeur} ajoutée. ${this.liste().length} sur ${SPECIALITES_MAX}.`);
  }

  protected retirer(specialite: string, champ: HTMLInputElement): void {
    this.enregistre.set(false);
    this.erreur.set(null);
    this.liste.update((l) => l.filter((s) => s !== specialite));
    this.annonces.announce(`${specialite} retirée.`);
    // Le bouton disparaît : le focus revient sur le champ de saisie.
    champ.focus();
  }

  protected enregistrer(): void {
    this.erreur.set(null);
    this.enregistre.set(false);
    this.envoi.set(true);
    this.api.specialites(this.liste()).subscribe({
      next: (p) => {
        this.liste.set(p.specialites ?? []);
        this.envoi.set(false);
        this.enregistre.set(true);
        this.enregistrees.emit(p);
      },
      error: (e: unknown) => {
        this.envoi.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
