import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { messageErreurApi } from '../admin/messages';
import { RegleFiliere, Regles, ReglesBinomeApi } from './regles-binome.api';
import { Etiquette } from '../commun/etiquette';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { Confirmation } from '../commun/confirmation';

/**
 * « Binômes par filière » : certaines années, un département veut que ses étudiants réalisent leur
 * PFE seuls. Le responsable de la filière (ou l'administrateur) interdit alors les binômes (US-20).
 */
@Component({
  selector: 'app-regles-binome',
  imports: [DatePipe, MatButtonModule, MatIconModule, Etiquette, EnTeteCarte, EtatVide],
  templateUrl: './regles-binome.html',
  styleUrls: ['../admin/structure/structure.scss', './regles-binome.scss'],
})
export class ReglesBinome implements OnInit {
  private readonly api = inject(ReglesBinomeApi);
  private readonly notification = inject(MatSnackBar);
  private readonly confirmation = inject(Confirmation);

  protected readonly regles = signal<Regles | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly envoi = signal<number | null>(null);

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.regles().subscribe({
      next: (r) => this.regles.set(r),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected interdire(f: RegleFiliere): void {
    const annee = this.regles()?.annee ?? '';
    let message = `Interdire les binômes en ${f.code} pour ${annee} ? Chaque étudiant réalisera son PFE seul.`;
    if (f.invitationsEnAttente > 0) {
      message += ` ${this.pluriel(f.invitationsEnAttente, 'invitation en attente sera annulée', 'invitations en attente seront annulées')} et leurs auteurs prévenus par e-mail.`;
    }
    if (f.binomesFormes > 0) {
      message += ` ${this.pluriel(f.binomesFormes, 'binôme déjà formé est conservé', 'binômes déjà formés sont conservés')}.`;
    }
    this.confirmation
      .demander({
        titre: `Interdire les binômes en ${f.code}`,
        message,
        action: 'Interdire',
        danger: f.invitationsEnAttente > 0,
      })
      .subscribe((oui) => {
        if (oui) {
          this.definir(f, false, `Binômes interdits en ${f.code}.`);
        }
      });
  }

  protected autoriser(f: RegleFiliere): void {
    this.definir(f, true, `Binômes autorisés en ${f.code}.`);
  }

  private definir(f: RegleFiliere, autorises: boolean, succes: string): void {
    this.envoi.set(f.filiereId);
    this.api.definir(f.filiereId, autorises).subscribe({
      next: (maj) => {
        this.envoi.set(null);
        this.regles.update((r) =>
          r
            ? { ...r, filieres: r.filieres.map((x) => (x.filiereId === maj.filiereId ? maj : x)) }
            : r,
        );
        this.notification.open(succes, 'OK', { duration: 5000 });
      },
      error: (e: unknown) => {
        this.envoi.set(null);
        this.notification.open(messageErreurApi(e), 'Fermer', { duration: 8000 });
      },
    });
  }

  private pluriel(n: number, un: string, plusieurs: string): string {
    return n === 1 ? `1 ${un}` : `${n} ${plusieurs}`;
  }
}
