import { COMMA, ENTER } from '@angular/cdk/keycodes';
import {
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  input,
  OnInit,
  signal,
  viewChild,
} from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatButtonModule } from '@angular/material/button';
import { MatChipInputEvent, MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatRadioModule } from '@angular/material/radio';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { AnneeActive } from '../core/annee/annee-active.service';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { focaliserApresRendu, focaliserPremiereErreur } from '../commun/focus';
import { FiliereOption, Sujet, SujetsApi } from './sujets.api';

export const MAX_TECHNOLOGIES = 10;

/**
 * Formulaire « Proposer un sujet » (US-14, BF-01), aussi utilisé pour modifier un brouillon ou un
 * sujet refusé (US-15, BF-02) quand l'URL porte un identifiant : /sujets/:id/modifier.
 * Trois cartes, erreurs sous les champs et focus sur la première erreur : US-67.
 */
@Component({
  selector: 'app-proposer-sujet',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatAutocompleteModule,
    MatButtonModule,
    MatChipsModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatRadioModule,
    MatSelectModule,
    EnTeteCarte,
  ],
  templateUrl: './proposer-sujet.html',
  styleUrls: ['../admin/structure/structure.scss', './proposer-sujet.scss'],
})
export class ProposerSujet implements OnInit {
  private readonly api = inject(SujetsApi);
  private readonly router = inject(Router);
  private readonly notification = inject(MatSnackBar);
  private readonly injector = inject(Injector);
  private readonly formulaire = viewChild.required<ElementRef<HTMLFormElement>>('formulaire');
  private readonly alerte = viewChild<ElementRef<HTMLElement>>('alerte');
  protected readonly annee = inject(AnneeActive).annee;
  protected readonly precisionAnnee = computed(() => {
    const a = this.annee();
    return a ? ` pour l'année ${a.libelle}` : '';
  });

  /** Identifiant du sujet à modifier ; absent pour une nouvelle proposition. */
  readonly id = input<string>();
  protected readonly enModification = computed(() => !!this.id());
  /** Sujet chargé en modification ; null tant qu'il n'est pas arrivé. */
  protected readonly existant = signal<Sujet | null>(null);
  protected readonly verrouille = computed(() => this.existant()?.modifiable === false);
  protected readonly envoiPossible = computed(() => {
    if (this.envoi()) {
      return false;
    }
    if (this.enModification()) {
      return this.existant()?.modifiable === true;
    }
    return !!this.annee();
  });

  protected readonly separateurs = [ENTER, COMMA] as const;
  protected readonly maxTechnologies = MAX_TECHNOLOGIES;
  protected readonly technologies = signal<string[]>([]);
  protected readonly filieres = signal<FiliereOption[]>([]);
  protected readonly domaines = signal<string[]>([]);
  protected readonly envoi = signal(false);
  protected readonly erreur = signal<string | null>(null);

  /** Filières regroupées par département, pour la liste de choix. */
  protected readonly groupes = computed(() => {
    const parDepartement = new Map<string, FiliereOption[]>();
    for (const f of this.filieres()) {
      parDepartement.set(f.departementNom, [...(parDepartement.get(f.departementNom) ?? []), f]);
    }
    return [...parDepartement].map(([departement, filieres]) => ({ departement, filieres }));
  });

  protected readonly form = inject(NonNullableFormBuilder).group({
    titre: ['', [Validators.required, Validators.maxLength(200)]],
    domaine: ['', [Validators.required, Validators.maxLength(100)]],
    nbEtudiants: [2, Validators.required],
    filiereIds: [[] as number[], Validators.required],
    description: ['', [Validators.required, Validators.maxLength(5000)]],
    objectifs: ['', [Validators.required, Validators.maxLength(3000)]],
    prerequis: ['', Validators.maxLength(2000)],
  });

  private readonly domaineSaisi = signal('');
  protected readonly suggestions = computed(() => {
    const saisie = this.domaineSaisi().trim().toLowerCase();
    return this.domaines().filter((d) => d.toLowerCase().includes(saisie));
  });

  ngOnInit(): void {
    this.api.filieres().subscribe({
      next: (f) => this.filieres.set(f),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
    this.api
      .domaines()
      .subscribe({ next: (d) => this.domaines.set(d), error: () => this.domaines.set([]) });
    this.form.controls.domaine.valueChanges.subscribe((v) => this.domaineSaisi.set(v));
    const id = this.id();
    if (id) {
      this.api.consulter(Number(id)).subscribe({
        next: (s) => this.remplir(s),
        error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
      });
    }
  }

  private remplir(s: Sujet): void {
    this.existant.set(s);
    this.form.setValue({
      titre: s.titre,
      domaine: s.domaine,
      nbEtudiants: s.nbEtudiants,
      filiereIds: s.filieres.map((f) => f.id),
      description: s.description,
      objectifs: s.objectifs,
      prerequis: s.prerequis ?? '',
    });
    this.technologies.set(s.technologies);
  }

  protected ajouterTechnologie(e: MatChipInputEvent): void {
    const valeur = e.value.trim();
    const liste = this.technologies();
    if (
      valeur &&
      liste.length < MAX_TECHNOLOGIES &&
      valeur.length <= 40 &&
      !liste.some((t) => t.toLowerCase() === valeur.toLowerCase())
    ) {
      this.technologies.set([...liste, valeur]);
    }
    e.chipInput.clear();
  }

  protected retirerTechnologie(t: string): void {
    this.technologies.update((liste) => liste.filter((x) => x !== t));
  }

  protected enregistrer(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      focaliserPremiereErreur(this.formulaire().nativeElement, this.form);
      return;
    }
    this.envoi.set(true);
    this.erreur.set(null);
    const demande = { ...this.form.getRawValue(), technologies: this.technologies() };
    const existant = this.existant();
    const envoi = existant ? this.api.modifier(existant.id, demande) : this.api.proposer(demande);
    envoi.subscribe({
      next: (s) => {
        const message = existant ? 'Sujet modifié.' : 'Sujet enregistré en brouillon.';
        this.notification.open(message, 'Fermer', { duration: 5000 });
        void this.router.navigate(['/sujets', s.id]);
      },
      error: (e: unknown) => {
        this.envoi.set(false);
        this.erreur.set(messageErreurApi(e));
        focaliserApresRendu(this.injector, () => this.alerte()?.nativeElement);
      },
    });
  }
}
