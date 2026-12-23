import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { messageErreurApi } from '../admin/messages';
import { Confirmation } from '../commun/confirmation';
import { genererCreneaux, minutes, nombreDeJours } from './creneaux';
import {
  Jour,
  JOURS,
  PeriodeFiliere,
  PeriodesApi,
  ReglagesPeriode,
  ValeursParDefaut,
} from './periodes.api';

export interface DonneesPeriodeDialog {
  filiere: PeriodeFiliere;
  defauts: ValeursParDefaut;
  annee: string;
  debutAnnee: string;
  finAnnee: string;
}

const hhmm = (h: string | null | undefined) => (h ? h.slice(0, 5) : '');

/**
 * Définition de la période des soutenances d'une filière (US-39). Les valeurs proposées viennent
 * du serveur (hypothèses H-05, H-06, H-09 du backlog, à confirmer par l'INSTA) ; l'aperçu du nombre
 * de créneaux est calculé ici, le serveur refait le calcul et reste seul juge.
 */
@Component({
  selector: 'app-periode-dialog',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatDialogModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
  ],
  templateUrl: './periode-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', './periode-dialog.scss'],
})
export class PeriodeDialog {
  private readonly api = inject(PeriodesApi);
  private readonly confirmation = inject(Confirmation);
  private readonly ref = inject(MatDialogRef<PeriodeDialog, PeriodeFiliere>);
  protected readonly data = inject<DonneesPeriodeDialog>(MAT_DIALOG_DATA);
  protected readonly joursSemaine = JOURS;

  private readonly existante = this.data.filiere.periode;
  private readonly d = this.data.defauts;

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    dateDebut: [this.existante?.dateDebut ?? '', Validators.required],
    dateFin: [this.existante?.dateFin ?? '', Validators.required],
    heureDebut: [hhmm(this.existante?.heureDebut ?? this.d.heureDebut), Validators.required],
    heureFin: [hhmm(this.existante?.heureFin ?? this.d.heureFin), Validators.required],
    dureeMinutes: [
      this.existante?.dureeMinutes ?? this.d.dureeMinutes,
      [
        Validators.required,
        Validators.min(this.d.dureeMinMinutes),
        Validators.max(this.d.dureeMaxMinutes),
      ],
    ],
    pauseDebut: [hhmm(this.existante?.pauseDebut)],
    pauseFin: [hhmm(this.existante?.pauseFin)],
  });
  protected readonly jours = signal<Jour[]>([...(this.existante?.jours ?? this.d.jours)]);

  private readonly valeur = toSignal(this.formulaire.valueChanges, {
    initialValue: this.formulaire.getRawValue(),
  });

  protected readonly reglages = computed<ReglagesPeriode>(() => {
    const v = { ...this.formulaire.getRawValue(), ...this.valeur() };
    return {
      dateDebut: v.dateDebut,
      dateFin: v.dateFin,
      heureDebut: v.heureDebut,
      heureFin: v.heureFin,
      dureeMinutes: Number(v.dureeMinutes),
      jours: this.jours(),
      pauseDebut: v.pauseDebut || null,
      pauseFin: v.pauseFin || null,
    };
  });
  protected readonly apercu = computed(() => genererCreneaux(this.reglages()));
  protected readonly nombreJours = computed(() => new Set(this.apercu().map((p) => p.date)).size);
  /** Premier problème à corriger, écrit en toutes lettres (pas seulement en couleur). */
  protected readonly probleme = computed(() => this.verifier(this.reglages()));

  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected basculerJour(jour: Jour, coche: boolean): void {
    this.jours.update((js) =>
      coche
        ? JOURS.map((j) => j.valeur).filter((j) => j === jour || js.includes(j))
        : js.filter((j) => j !== jour),
    );
  }

  protected enregistrer(): void {
    if (this.formulaire.invalid || this.probleme()) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const existants = this.data.filiere.creneaux.length;
    if (existants === 0) {
      this.envoyer(false);
      return;
    }
    // US-41 : un planning brouillon utilise ces créneaux ; il part avec eux (H-11).
    const planifiees = this.data.filiere.soutenancesPlanifiees;
    const planning =
      planifiees === null
        ? ''
        : ` Le planning brouillon (${planifiees} soutenance${planifiees > 1 ? 's' : ''}) ` +
          'qui les utilise sera supprimé : il faudra le générer à nouveau.';
    this.confirmation
      .demander({
        titre: 'Régénérer les créneaux',
        message:
          `Les ${existants} créneaux actuels de ${this.data.filiere.code} seront remplacés par ` +
          `${this.apercu().length} nouveaux créneaux.${planning} Continuer ?`,
        action: 'Régénérer',
      })
      .subscribe((oui) => {
        if (oui) {
          this.envoyer(true);
        }
      });
  }

  private envoyer(remplacer: boolean): void {
    this.enCours.set(true);
    this.erreur.set(null);
    this.api.definir(this.data.filiere.filiereId, { ...this.reglages(), remplacer }).subscribe({
      next: (f) => this.ref.close(f),
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  private verifier(r: ReglagesPeriode): string | null {
    const d = this.data;
    if (!r.dateDebut || !r.dateFin || !r.heureDebut || !r.heureFin) {
      return null; // les champs obligatoires signalent eux-mêmes ce qui manque
    }
    if (r.dateFin < r.dateDebut) {
      return 'La date de fin doit suivre la date de début.';
    }
    if (r.dateDebut < d.debutAnnee || r.dateFin > d.finAnnee) {
      return `La période doit être comprise dans l'année ${d.annee}.`;
    }
    if (nombreDeJours(r.dateDebut, r.dateFin) > d.defauts.joursMax) {
      return `La période ne peut pas dépasser ${d.defauts.joursMax} jours.`;
    }
    if (minutes(r.heureFin) <= minutes(r.heureDebut)) {
      return "L'heure de fin de la journée doit suivre l'heure de début.";
    }
    return this.verifierPause(r) ?? this.verifierJours(r);
  }

  private verifierPause(r: ReglagesPeriode): string | null {
    if (!r.pauseDebut !== !r.pauseFin) {
      return 'Indiquez le début et la fin de la pause de midi, ou aucun des deux.';
    }
    if (r.pauseDebut && r.pauseFin) {
      if (minutes(r.pauseFin) <= minutes(r.pauseDebut)) {
        return 'La fin de la pause de midi doit suivre son début.';
      }
      if (
        minutes(r.pauseDebut) < minutes(r.heureDebut) ||
        minutes(r.pauseFin) > minutes(r.heureFin)
      ) {
        return 'La pause de midi doit être comprise dans la journée de soutenances.';
      }
    }
    return null;
  }

  private verifierJours(r: ReglagesPeriode): string | null {
    if (r.jours.length === 0) {
      return 'Cochez au moins un jour de la semaine.';
    }
    if (this.formulaire.controls.dureeMinutes.valid && this.apercu().length === 0) {
      return 'Ces réglages ne donnent aucun créneau : vérifiez les jours cochés, les heures et la durée.';
    }
    return null;
  }
}
