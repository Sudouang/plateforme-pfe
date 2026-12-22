import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import {
  catchError,
  debounceTime,
  distinctUntilChanged,
  EMPTY,
  map,
  merge,
  Subject,
  switchMap,
} from 'rxjs';
import { messageErreurApi } from '../admin/messages';
import { Catalogue as Reponse, FiltresCatalogue, SujetsApi } from './sujets.api';
import { BarreFiltres } from '../commun/barre-filtres';
import { Etiquette } from '../commun/etiquette';
import { EtatVide } from '../commun/etat-vide';

/** Délai après la dernière frappe avant de relancer la recherche par mot-clé. */
export const DELAI_RECHERCHE_MS = 300;

/**
 * Catalogue des sujets validés de l'année active (US-17, BF-04). Un étudiant n'y voit que les sujets
 * de sa filière ; les filtres se combinent et la liste se met à jour à chaque changement.
 * Barre de filtres sur une ligne et étiquettes de la charte : US-67.
 */
@Component({
  selector: 'app-catalogue',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatSelectModule,
    BarreFiltres,
    Etiquette,
    EtatVide,
  ],
  templateUrl: './catalogue.html',
  styleUrls: ['../admin/structure/structure.scss', './sujets.scss', './catalogue.scss'],
})
export class Catalogue implements OnInit {
  private readonly api = inject(SujetsApi);
  private readonly destroyRef = inject(DestroyRef);
  private readonly relancer = new Subject<void>();
  private readonly fb = inject(NonNullableFormBuilder);

  // 0 = « toutes » / « tous » : mat-select n'affiche pas l'option dont la valeur est null.
  protected readonly filtres = this.fb.group({
    texte: '',
    filiere: 0,
    domaine: '',
    technologie: '',
    encadrant: 0,
  });
  protected readonly reponse = signal<Reponse | null>(null);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);
  protected readonly filtreActif = signal(false);

  protected readonly decompte = computed(() => {
    const r = this.reponse();
    if (!r) {
      return '';
    }
    const n = r.sujets.length;
    const sujets = n > 1 ? `${n} sujets` : `${n} sujet`;
    return n === r.totalVisible ? sujets : `${sujets} sur ${r.totalVisible}`;
  });

  ngOnInit(): void {
    const texte = this.filtres.controls.texte.valueChanges.pipe(
      debounceTime(DELAI_RECHERCHE_MS),
      map((t) => t.trim()),
      distinctUntilChanged(),
    );
    const autres = merge(
      this.filtres.controls.filiere.valueChanges,
      this.filtres.controls.domaine.valueChanges,
      this.filtres.controls.technologie.valueChanges,
      this.filtres.controls.encadrant.valueChanges,
    );
    merge(texte, autres, this.relancer)
      .pipe(
        // Une erreur n'arrête pas le catalogue : le filtre suivant relance une requête.
        switchMap(() => {
          this.chargement.set(true);
          return this.api.catalogue(this.valeurs()).pipe(
            catchError((e: unknown) => {
              this.chargement.set(false);
              this.erreur.set(messageErreurApi(e));
              return EMPTY;
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((r) => this.afficher(r));
    this.relancer.next();
  }

  protected reessayer(): void {
    this.relancer.next();
  }

  protected reinitialiser(): void {
    this.filtres.reset({}, { emitEvent: false });
    this.relancer.next();
  }

  private afficher(r: Reponse): void {
    this.reponse.set(r);
    this.chargement.set(false);
    this.erreur.set(null);
    const f = this.valeurs();
    this.filtreActif.set(
      f.texte.trim() !== '' ||
        f.filiere !== null ||
        f.domaine !== '' ||
        f.technologie !== '' ||
        f.encadrant !== null,
    );
  }

  private valeurs(): FiltresCatalogue {
    const f = this.filtres.getRawValue();
    return { ...f, filiere: f.filiere || null, encadrant: f.encadrant || null };
  }
}
