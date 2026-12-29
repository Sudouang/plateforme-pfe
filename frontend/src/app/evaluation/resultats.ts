import { LiveAnnouncer } from '@angular/cdk/a11y';
import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';
import { hhmm } from '../soutenances/disponibilites';
import { ROLES_JURY } from '../soutenances/planning.api';
import { enregistrer } from '../sujets/sujets.api';
import {
  ResultatJure,
  Resultats,
  ResultatsApi,
  ResultatsFiliere,
  ResultatSoutenance,
} from './resultats.api';

/**
 * « Résultats » (US-51) : le responsable de la filière, ou l'administrateur, suit la notation de chaque
 * soutenance et lit sa note finale une fois tout noté. Les règles de calcul sont provisoires (H-35 à H-38).
 */
@Component({
  selector: 'app-resultats',
  imports: [
    DatePipe,
    DecimalPipe,
    MatButtonModule,
    MatIconModule,
    Chargement,
    EnTeteCarte,
    EtatVide,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './resultats.html',
  styleUrls: ['../admin/structure/structure.scss', './resultats.scss'],
})
export class PageResultats implements OnInit {
  private readonly api = inject(ResultatsApi);
  private readonly annonceur = inject(LiveAnnouncer);

  protected readonly resultats = signal<Resultats | null>(null);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);
  /** Soutenance dont le procès-verbal est en cours de création. */
  protected readonly enCreation = signal<number | null>(null);
  protected readonly refus = signal<{ id: number; message: string } | null>(null);
  protected readonly hhmm = hhmm;
  protected readonly roles = ROLES_JURY;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.resultats().subscribe({
      next: (r) => {
        this.chargement.set(false);
        this.resultats.set(r);
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  /** Télécharge le procès-verbal ; un refus (une note effacée entre-temps…) s'affiche sous la soutenance. */
  protected procesVerbal(s: ResultatSoutenance): void {
    if (this.enCreation() !== null) {
      return;
    }
    this.enCreation.set(s.id);
    this.refus.set(null);
    this.api.procesVerbal(s.id).subscribe({
      next: (fichier) => {
        this.enCreation.set(null);
        enregistrer(fichier);
        this.annonceur.announce(`Procès-verbal de ${s.projet} téléchargé.`, 'polite');
      },
      error: (e: unknown) => {
        this.enCreation.set(null);
        this.refus.set({ id: s.id, message: messageErreurApi(e) });
      },
    });
  }

  /** « 2 notes finales sur 5 soutenances », pour situer la filière d'un coup d'œil. */
  protected bilan(f: ResultatsFiliere): string {
    const total = f.soutenances.length;
    const faites = f.soutenances.filter((s) => s.noteFinale !== null).length;
    return `${faites} ${faites > 1 ? 'notes finales' : 'note finale'} sur ${total} soutenance${total > 1 ? 's' : ''}`;
  }

  /** Les jurés dont il manque au moins une note. */
  protected attendus(s: ResultatSoutenance, f: ResultatsFiliere): ResultatJure[] {
    return s.jury.filter((j) => j.notesSaisies < f.criteres.length);
  }

  /** Les jurés dont le serveur a envoyé les notes : tous, seulement soi, ou personne. */
  protected detail(s: ResultatSoutenance): ResultatJure[] {
    return s.jury.filter((j) => j.notes !== null);
  }
}
