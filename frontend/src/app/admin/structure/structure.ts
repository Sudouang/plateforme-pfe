import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { forkJoin } from 'rxjs';
import { DepartementDialog } from './departement-dialog';
import { DonneesFiliereDialog, FiliereDialog } from './filiere-dialog';
import { messageErreurApi } from '../messages';
import { Departement, Filiere, LIBELLES_NIVEAUX, StructureApi } from './structure.api';
import { Etiquette } from '../../commun/etiquette';
import { CarteIndicateur } from '../../commun/carte-indicateur';
import { EnTeteCarte } from '../../commun/en-tete-carte';
import { EtatVide } from '../../commun/etat-vide';
import { Chargement } from '../../commun/chargement';

/** Écran « Départements et filières » de l'administrateur (US-10, maquette 02). */
@Component({
  selector: 'app-structure',
  imports: [
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatSelectModule,
    MatTooltipModule,
    Etiquette,
    CarteIndicateur,
    EnTeteCarte,
    EtatVide,
    Chargement,
  ],
  templateUrl: './structure.html',
  styleUrl: './structure.scss',
})
export class Structure implements OnInit {
  private readonly api = inject(StructureApi);
  private readonly dialogue = inject(MatDialog);
  private readonly notification = inject(MatSnackBar);

  protected readonly departements = signal<Departement[]>([]);
  protected readonly filieres = signal<Filiere[]>([]);
  protected readonly filtreDepartement = signal<number | null>(null);
  protected readonly chargement = signal(true);
  protected readonly erreurChargement = signal<string | null>(null);
  protected readonly libellesNiveaux = LIBELLES_NIVEAUX;

  protected readonly filieresAffichees = computed(() => {
    const filtre = this.filtreDepartement();
    return filtre ? this.filieres().filter((f) => f.departementId === filtre) : this.filieres();
  });
  protected readonly filieresActives = computed(
    () => this.filieres().filter((f) => f.actif).length,
  );

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    forkJoin([this.api.departements(), this.api.filieres()]).subscribe({
      next: ([departements, filieres]) => {
        this.departements.set(departements);
        this.filieres.set(filieres);
        this.erreurChargement.set(null);
        this.chargement.set(false);
      },
      error: (e: unknown) => {
        this.erreurChargement.set(messageErreurApi(e));
        this.chargement.set(false);
      },
    });
  }

  protected editerDepartement(departement: Departement | null = null): void {
    this.dialogue
      .open(DepartementDialog, { data: departement })
      .afterClosed()
      .subscribe((resultat) => {
        if (resultat) {
          this.informer(departement ? 'Département modifié.' : 'Département créé.');
          this.charger();
        }
      });
  }

  protected editerFiliere(filiere: Filiere | null = null): void {
    const data: DonneesFiliereDialog = { filiere, departements: this.departements() };
    this.dialogue
      .open(FiliereDialog, { data })
      .afterClosed()
      .subscribe((resultat) => {
        if (resultat) {
          this.informer(filiere ? 'Filière modifiée.' : 'Filière créée.');
          this.charger();
        }
      });
  }

  protected basculerDepartement(d: Departement): void {
    if (
      d.actif &&
      d.nombreFilieres > 0 &&
      !confirm(`Désactiver « ${d.nom} » désactivera aussi ses filières. Continuer ?`)
    ) {
      return;
    }
    this.api.activerDepartement(d.id, !d.actif).subscribe({
      next: () => {
        this.informer(d.actif ? 'Département désactivé.' : 'Département réactivé.');
        this.charger();
      },
      error: (e: unknown) => this.informer(messageErreurApi(e)),
    });
  }

  protected basculerFiliere(f: Filiere): void {
    this.api.activerFiliere(f.id, !f.actif).subscribe({
      next: () => {
        this.informer(f.actif ? 'Filière désactivée.' : 'Filière réactivée.');
        this.charger();
      },
      error: (e: unknown) => this.informer(messageErreurApi(e)),
    });
  }

  private informer(message: string): void {
    this.notification.open(message, 'Fermer', { duration: 4000 });
  }
}
