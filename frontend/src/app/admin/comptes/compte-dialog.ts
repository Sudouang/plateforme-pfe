import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { Observable } from 'rxjs';
import { LIBELLES_ROLES, Role } from '../../core/auth/auth.service';
import { messageErreurApi } from '../messages';
import { StructureApi } from '../structure/structure.api';
import { Compte, ComptesApi, DemandeCompte } from './comptes.api';

const ROLES_ENSEIGNANT: Role[] = ['ENSEIGNANT', 'RESPONSABLE'];

/** Création ou modification d'un compte ; les champs du profil suivent le rôle choisi. */
@Component({
  selector: 'app-compte-dialog',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  templateUrl: './compte-dialog.html',
  styleUrl: '../structure/dialogues.scss',
})
export class CompteDialog {
  private readonly api = inject(ComptesApi);
  private readonly structure = inject(StructureApi);
  private readonly ref = inject(MatDialogRef<CompteDialog, Compte>);
  protected readonly existant = inject<Compte | null>(MAT_DIALOG_DATA, { optional: true });

  protected readonly roles = Object.keys(LIBELLES_ROLES) as Role[];
  protected readonly libellesRoles = LIBELLES_ROLES;
  protected readonly filieres = toSignal(this.structure.filieres(), { initialValue: [] });
  protected readonly departements = toSignal(this.structure.departements(), { initialValue: [] });
  protected readonly filieresActives = computed(() =>
    this.filieres().filter((f) => f.actif || f.id === this.existant?.filiereId),
  );
  protected readonly departementsActifs = computed(() =>
    this.departements().filter((d) => d.actif || d.id === this.existant?.departementId),
  );

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    prenom: [this.existant?.prenom ?? '', [Validators.required, Validators.maxLength(100)]],
    nom: [this.existant?.nom ?? '', [Validators.required, Validators.maxLength(100)]],
    email: [this.existant?.email ?? '', [Validators.required, Validators.email]],
    role: [this.existant?.role ?? ('ETUDIANT' as Role), Validators.required],
    matricule: [this.existant?.matricule ?? '', Validators.maxLength(30)],
    filiereId: [this.existant?.filiereId ?? 0],
    grade: [this.existant?.grade ?? '', Validators.maxLength(60)],
    departementId: [this.existant?.departementId ?? 0],
    capaciteEncadrement: [this.existant?.capaciteEncadrement ?? 5, [Validators.min(0), Validators.max(30)]],
    entreprise: [this.existant?.entreprise ?? '', Validators.maxLength(150)],
    fonction: [this.existant?.fonction ?? '', Validators.maxLength(100)],
  });
  protected readonly role = toSignal(this.formulaire.controls.role.valueChanges, {
    initialValue: this.formulaire.controls.role.value,
  });
  protected readonly estEtudiant = computed(() => this.role() === 'ETUDIANT');
  protected readonly estEnseignant = computed(() => ROLES_ENSEIGNANT.includes(this.role()));
  protected readonly estExterne = computed(() => this.role() === 'ENCADRANT_EXTERNE');

  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected enregistrer(): void {
    const v = this.formulaire.getRawValue();
    const manque =
      (this.estEtudiant() && (!v.matricule.trim() || !v.filiereId)) ||
      (this.estEnseignant() && !v.departementId) ||
      (this.estExterne() && !v.entreprise.trim());
    if (this.formulaire.invalid || manque) {
      this.formulaire.markAllAsTouched();
      this.erreur.set(manque ? 'Complétez les informations propres au rôle choisi.' : null);
      return;
    }
    const demande: DemandeCompte = {
      nom: v.nom,
      prenom: v.prenom,
      email: v.email.trim(),
      role: v.role,
      matricule: this.estEtudiant() ? v.matricule : null,
      filiereId: this.estEtudiant() ? v.filiereId : null,
      grade: this.estEnseignant() ? v.grade : null,
      departementId: this.estEnseignant() ? v.departementId : null,
      capaciteEncadrement: this.estEnseignant() ? v.capaciteEncadrement : null,
      entreprise: this.estExterne() ? v.entreprise : null,
      fonction: this.estExterne() ? v.fonction : null,
    };
    const appel: Observable<Compte> = this.existant
      ? this.api.modifier(this.existant.id, demande)
      : this.api.creer(demande);
    this.enCours.set(true);
    this.erreur.set(null);
    appel.subscribe({
      next: (c) => this.ref.close(c),
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
