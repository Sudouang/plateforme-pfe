import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { messageErreurApi } from '../admin/messages';
import { CalendrierFiliere, Calendriers, VoeuxApi } from './voeux.api';
import { Etiquette } from '../commun/etiquette';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { Confirmation } from '../commun/confirmation';

/** Aujourd'hui au format des champs date (aaaa-mm-jj), heure locale. */
function aujourdhui(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/**
 * « Vœux par filière » : le responsable de la filière (ou l'administrateur) fixe la date limite des
 * vœux de l'année active (US-22). Les vœux sont ouverts jusqu'à la fin de ce jour.
 */
@Component({
  selector: 'app-calendrier-voeux',
  imports: [DatePipe, MatButtonModule, MatIconModule, Etiquette, EnTeteCarte, EtatVide],
  templateUrl: './calendrier-voeux.html',
  styleUrls: ['../admin/structure/structure.scss', './calendrier-voeux.scss'],
})
export class CalendrierVoeux implements OnInit {
  private readonly api = inject(VoeuxApi);
  private readonly notification = inject(MatSnackBar);
  private readonly confirmation = inject(Confirmation);

  protected readonly aujourdhui = aujourdhui();
  protected readonly calendriers = signal<Calendriers | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly envoi = signal<number | null>(null);
  /** Date saisie par filière, avant enregistrement. */
  protected readonly saisies = signal<Record<number, string>>({});

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.calendriers().subscribe({
      next: (c) => {
        this.calendriers.set(c);
        this.saisies.set(
          Object.fromEntries(c.filieres.map((f) => [f.filiereId, f.dateLimite ?? ''])),
        );
      },
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected saisir(f: CalendrierFiliere, valeur: string): void {
    this.saisies.update((s) => ({ ...s, [f.filiereId]: valeur }));
  }

  protected modifiee(f: CalendrierFiliere): boolean {
    const saisie = this.saisies()[f.filiereId] ?? '';
    return saisie !== '' && saisie !== (f.dateLimite ?? '');
  }

  protected enregistrer(f: CalendrierFiliere): void {
    const date = this.saisies()[f.filiereId];
    if (f.dateLimite === null || f.ouverts) {
      this.fixer(f, date);
      return;
    }
    this.confirmation
      .demander({
        titre: `Rouvrir les vœux de ${f.code}`,
        message:
          `Les vœux de ${f.code} sont clos. Repousser la date limite les rouvre, et l'affectation ` +
          "déjà lancée pour cette filière, s'il y en a une, sera effacée. Continuer ?",
        action: 'Repousser la date',
        danger: true,
      })
      .subscribe((oui) => {
        if (oui) {
          this.fixer(f, date);
        }
      });
  }

  private fixer(f: CalendrierFiliere, date: string): void {
    this.envoi.set(f.filiereId);
    this.api.fixer(f.filiereId, date).subscribe({
      next: (maj) => {
        this.envoi.set(null);
        this.calendriers.update((c) =>
          c
            ? { ...c, filieres: c.filieres.map((x) => (x.filiereId === maj.filiereId ? maj : x)) }
            : c,
        );
        this.notification.open(`Date limite des vœux enregistrée pour ${f.code}.`, 'OK', {
          duration: 5000,
        });
      },
      error: (e: unknown) => {
        this.envoi.set(null);
        this.notification.open(messageErreurApi(e), 'Fermer', { duration: 8000 });
      },
    });
  }
}
