import {
  ChangeDetectionStrategy,
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  OnInit,
  signal,
  viewChild,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { focaliserApresRendu } from '../commun/focus';
import { PointsAConfirmer } from './points-a-confirmer';
import {
  Candidats,
  ConfirmationReprise,
  FiliereReprise,
  libelleEncadrant,
  Reprises,
  ReprisesApi,
} from './reprises.api';

/** Combien d'années passées proposer. */
const ANNEES = 10;

/** « 2026-2027 » → « 2025-2026 », « 2024-2025 »… */
export function anneesPassees(active: string): string[] {
  const debut = Number(active.slice(0, 4));
  return Array.from({ length: ANNEES }, (_, i) => `${debut - i - 1}-${debut - i}`);
}

/**
 * « Ajouter un projet d'avant la plateforme » (US-80) : un étudiant qui n'a pas encore soutenu continue le
 * projet qu'il avait commencé avant que l'INSTA utilise la plateforme.
 */
@Component({
  selector: 'app-anterieur-dialog',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    Chargement,
    PointsAConfirmer,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './anterieur-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', './anterieur-dialog.scss'],
})
export class AnterieurDialog implements OnInit {
  private readonly api = inject(ReprisesApi);
  private readonly injector = inject(Injector);
  private readonly ref = inject(MatDialogRef<AnterieurDialog, Reprises>);
  protected readonly filieres = inject<FiliereReprise[]>(MAT_DIALOG_DATA);
  private readonly alerte = viewChild<ElementRef<HTMLElement>>('alerte');
  protected readonly points = viewChild(PointsAConfirmer);

  protected readonly filiereId = signal(this.filieres[0].id);
  protected readonly candidats = signal<Candidats | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);
  /** Chaque relecture de la situation redemande la confirmation. */
  protected readonly lecture = signal(0);
  protected readonly libelle = libelleEncadrant;
  protected readonly annees = computed(() => anneesPassees(this.candidats()?.anneeActive ?? ''));

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    etudiant: [0, Validators.min(1)],
    second: [0],
    annee: ['', Validators.required],
    titre: ['', [Validators.required, Validators.maxLength(200)]],
    domaine: ['', [Validators.required, Validators.maxLength(100)]],
    description: ['', [Validators.required, Validators.maxLength(5000)]],
    encadrantId: [0, Validators.min(1)],
  });
  private readonly valeurs = toSignal(this.formulaire.valueChanges, {
    initialValue: this.formulaire.value,
  });
  protected readonly seconds = computed(() =>
    (this.candidats()?.etudiants ?? []).filter((e) => e.id !== this.valeurs().etudiant),
  );
  protected readonly aConfirmer = computed<ConfirmationReprise[]>(() => {
    const c = this.candidats();
    const v = this.valeurs();
    const membres = (c?.etudiants ?? []).filter((e) => e.id === v.etudiant || e.id === v.second);
    const encadrant = c?.encadrants.find((e) => e.id === v.encadrantId);
    return [...membres.map((m) => m.confirmation), encadrant?.confirmation].filter(
      (p): p is ConfirmationReprise => !!p,
    );
  });

  ngOnInit(): void {
    this.charger();
  }

  protected changerFiliere(id: number): void {
    this.filiereId.set(id);
    this.erreur.set(null);
    this.candidats.set(null);
    this.formulaire.patchValue({ etudiant: 0, second: 0 });
    this.charger();
  }

  protected ajouter(): void {
    const v = this.formulaire.getRawValue();
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    if (this.enCours() || !this.points()?.confirme()) {
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    this.api
      .ajouter(this.filiereId(), {
        etudiants: [v.etudiant, v.second].filter((id) => id > 0),
        titre: v.titre,
        domaine: v.domaine,
        description: v.description,
        encadrantId: v.encadrantId,
        annee: v.annee,
        confirmations: this.aConfirmer().map((c) => c.code),
      })
      .subscribe({
        next: (l) => this.ref.close(l),
        error: (e: unknown) => {
          this.enCours.set(false);
          this.signaler(e);
          this.charger();
        },
      });
  }

  /** Relu aussi après un refus : la saisie reste, mais la confirmation est à redonner. */
  private charger(): void {
    const filiere = this.filiereId();
    this.api.candidats(filiere).subscribe({
      next: (c) => {
        if (filiere !== this.filiereId()) {
          return;
        }
        const possibles = c.etudiants.map((e) => e.id);
        const { etudiant, second } = this.formulaire.getRawValue();
        this.formulaire.patchValue({
          etudiant: possibles.includes(etudiant) ? etudiant : 0,
          second: possibles.includes(second) ? second : 0,
        });
        this.lecture.update((n) => n + 1);
        this.candidats.set(c);
      },
      error: (e: unknown) => {
        this.candidats.set(null);
        this.signaler(e);
      },
    });
  }

  private signaler(e: unknown): void {
    this.erreur.set(messageErreurApi(e));
    // Le message est en haut, le bouton en bas : le focus fait défiler jusqu'au message.
    focaliserApresRendu(this.injector, () => this.alerte()?.nativeElement);
  }
}
