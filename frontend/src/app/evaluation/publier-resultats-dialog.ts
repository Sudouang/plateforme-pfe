import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { ApercuPublication, ProjetNonPublie, ResultatsApi } from './resultats.api';

export interface DonneesPublierResultats {
  filiereId: number;
  code: string;
}

/**
 * « Publier les résultats » (US-52) : compte et nomme les résultats qui seront publiés, puis ceux qui ne
 * le seront pas, avec la raison. Le dialogue renvoie la liste vue : le serveur refuse de publier si elle
 * a changé. Le focus part sur « Annuler », car une publication ne s'annule pas.
 */
@Component({
  selector: 'app-publier-resultats-dialog',
  imports: [MatButtonModule, MatDialogModule, MatIconModule, Chargement],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './publier-resultats-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', './publier-resultats-dialog.scss'],
})
export class PublierResultatsDialog implements OnInit {
  private readonly api = inject(ResultatsApi);
  private readonly ref = inject(MatDialogRef<PublierResultatsDialog, string>);
  protected readonly data = inject<DonneesPublierResultats>(MAT_DIALOG_DATA);
  protected readonly apercu = signal<ApercuPublication | null>(null);
  protected readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    this.api.apercuPublication(this.data.filiereId).subscribe({
      next: (a) => this.apercu.set(a),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected publier(a: ApercuPublication): void {
    this.ref.close(a.liste);
  }

  protected s(nombre: number): string {
    return nombre > 1 ? 's' : '';
  }

  protected raison(p: ProjetNonPublie): string {
    switch (p.raison) {
      case 'NON_VALIDEE':
        return 'notes pas encore validées';
      case 'NOTE_MANQUANTE':
        return `note manquante (${p.notesSaisies} sur ${p.notesAttendues})`;
      case 'NON_PLACEE':
        return 'soutenance non placée dans le planning';
    }
  }
}
