import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { debounceTime, Subject } from 'rxjs';
import { AuthService, LIBELLES_ROLES, Role } from '../../core/auth/auth.service';
import { messageErreurApi } from '../messages';
import { CompteDialog } from './compte-dialog';
import { ColonneComptes, Compte, ComptesApi, CriteresComptes } from './comptes.api';
import { ImportDialog } from './import-dialog';
import { Etiquette } from '../../commun/etiquette';
import { EtatVide } from '../../commun/etat-vide';
import { Chargement } from '../../commun/chargement';
import { Confirmation } from '../../commun/confirmation';
import { ColonneTriable, Tri } from '../../commun/colonne-triable';

/** Écran « Comptes utilisateurs » de l'administrateur (US-11, import CSV : US-12). */
@Component({
  selector: 'app-comptes',
  imports: [
    FormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatPaginatorModule,
    MatSelectModule,
    MatTooltipModule,
    Etiquette,
    EtatVide,
    Chargement,
    ColonneTriable,
  ],
  templateUrl: './comptes.html',
  styleUrls: ['../structure/structure.scss', './comptes.scss'],
})
export class Comptes implements OnInit {
  private readonly api = inject(ComptesApi);
  private readonly dialogue = inject(MatDialog);
  private readonly notification = inject(MatSnackBar);
  private readonly confirmation = inject(Confirmation);
  private readonly saisie = new Subject<void>();

  protected readonly moi = inject(AuthService).utilisateur;
  protected readonly roles = Object.keys(LIBELLES_ROLES) as Role[];
  protected readonly libellesRoles = LIBELLES_ROLES;
  protected readonly comptes = signal<Compte[]>([]);
  protected readonly total = signal(0);
  protected readonly chargement = signal(true);
  protected readonly erreurChargement = signal<string | null>(null);
  protected readonly criteres = signal<CriteresComptes>({
    role: null,
    actif: null,
    recherche: '',
    page: 0,
    taille: 20,
    tri: { colonne: 'nom', sens: 'asc' },
  });

  constructor() {
    this.saisie.pipe(debounceTime(300)).subscribe(() => this.charger());
  }

  ngOnInit(): void {
    this.charger();
  }

  protected filtrer(changement: Partial<CriteresComptes>, attendre = false): void {
    this.criteres.update((c) => ({ ...c, ...changement, page: 0 }));
    if (attendre) {
      this.saisie.next();
    } else {
      this.charger();
    }
  }

  /** Le tri se fait sur le serveur (US-69) : on revient à la première page. */
  protected trier(tri: Tri): void {
    this.filtrer({ tri: tri as Tri<ColonneComptes> });
  }

  protected changerPage(e: PageEvent): void {
    this.criteres.update((c) => ({ ...c, page: e.pageIndex, taille: e.pageSize }));
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.api.rechercher(this.criteres()).subscribe({
      next: (p) => {
        this.comptes.set(p.contenu);
        this.total.set(p.total);
        this.erreurChargement.set(null);
        this.chargement.set(false);
      },
      error: (e: unknown) => {
        this.erreurChargement.set(messageErreurApi(e));
        this.chargement.set(false);
      },
    });
  }

  protected editer(compte: Compte | null = null): void {
    this.dialogue
      .open(CompteDialog, { data: compte })
      .afterClosed()
      .subscribe((resultat) => {
        if (resultat) {
          this.informer(compte ? 'Compte modifié.' : 'Compte créé.');
          this.charger();
        }
      });
  }

  protected importer(): void {
    this.dialogue
      .open(ImportDialog, { maxWidth: '95vw' })
      .afterClosed()
      .subscribe((nombre) => {
        if (nombre) {
          this.informer(
            `${nombre} étudiant${nombre > 1 ? 's' : ''} importé${nombre > 1 ? 's' : ''}. ` +
              "Les e-mails d'activation partent en arrière-plan.",
          );
          this.charger();
        }
      });
  }

  /** Désactiver demande confirmation (US-69) ; réactiver, non. */
  protected basculer(c: Compte): void {
    if (!c.actif) {
      this.activer(c);
      return;
    }
    this.confirmation
      .demander({
        titre: 'Désactiver le compte',
        message:
          `Désactiver le compte de ${c.prenom} ${c.nom} (${c.email}) ? Cette personne ne pourra ` +
          'plus se connecter ; vous pourrez réactiver le compte plus tard.',
        action: 'Désactiver',
      })
      .subscribe((oui) => {
        if (oui) {
          this.activer(c);
        }
      });
  }

  private activer(c: Compte): void {
    this.api.activer(c.id, !c.actif).subscribe({
      next: () => {
        this.informer(c.actif ? 'Compte désactivé.' : 'Compte réactivé.');
        this.charger();
      },
      error: (e: unknown) => this.informer(messageErreurApi(e)),
    });
  }

  protected renvoyerInvitation(c: Compte): void {
    this.api.renvoyerInvitation(c.id).subscribe({
      next: () => this.informer(`Lien d'activation envoyé à ${c.email}.`),
      error: (e: unknown) => this.informer(messageErreurApi(e)),
    });
  }

  protected detail(c: Compte): string {
    if (c.role === 'ETUDIANT') {
      return `${c.matricule} · ${c.filiereNom}`;
    }
    if (c.departementNom) {
      return [c.grade, c.departementNom].filter(Boolean).join(' · ');
    }
    if (c.entreprise) {
      return [c.fonction, c.entreprise].filter(Boolean).join(' · ');
    }
    return '—';
  }

  private informer(message: string): void {
    this.notification.open(message, 'Fermer', { duration: 5000 });
  }
}
