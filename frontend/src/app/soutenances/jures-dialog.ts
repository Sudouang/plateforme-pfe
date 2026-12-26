import { DatePipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { messageErreurApi } from '../admin/messages';
import { Chargement } from '../commun/chargement';
import { JuresApi, JuresFiliere, JureVue } from './jures.api';

export interface DonneesJuresDialog {
  filiereId: number;
  code: string;
}

/** Jurés d'un même département, dans l'ordre donné par le serveur. */
interface Groupe {
  titre: string;
  jures: JureVue[];
}

/** Jurés nécessaires quand l'encadrant est externe : président, rapporteur et examinateur. */
export const JURES_AVEC_EXTERNE = 3;

/** Texte de recherche sans accents ni majuscules. */
const simplifier = (texte: string) =>
  texte
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase();

/**
 * « Jurés autorisés » d'une filière (US-75, H-21 : choix provisoire, à confirmer par l'INSTA) : le
 * président, le rapporteur et l'examinateur du planning sont choisis dans cette liste. Tant qu'elle
 * n'est pas enregistrée, le serveur propose les enseignants du département de la filière.
 */
@Component({
  selector: 'app-jures-dialog',
  imports: [
    DatePipe,
    FormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatDialogModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    Chargement,
  ],
  templateUrl: './jures-dialog.html',
  styleUrls: ['../admin/structure/dialogues.scss', './jures-dialog.scss'],
})
export class JuresDialog implements OnInit {
  private readonly api = inject(JuresApi);
  private readonly ref = inject(MatDialogRef<JuresDialog, JuresFiliere>);
  protected readonly data = inject<DonneesJuresDialog>(MAT_DIALOG_DATA);

  protected readonly liste = signal<JuresFiliere | null>(null);
  protected readonly coches = signal<ReadonlySet<number>>(new Set());
  protected readonly recherche = signal('');
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);
  /** La liste n'a pas pu être lue : rien à enregistrer. */
  protected readonly lectureImpossible = signal(false);

  /** Jurés cochés qui peuvent siéger : seuls ceux-là comptent pour le minimum. */
  protected readonly actifsCoches = computed(
    () => this.liste()?.jures.filter((j) => j.actif && this.coches().has(j.id)).length ?? 0,
  );

  /** Ce qui empêche d'enregistrer, en toutes lettres ; null si rien. */
  protected readonly probleme = computed(() => {
    const l = this.liste();
    return l && this.actifsCoches() < l.minimum
      ? `Cochez au moins ${l.minimum} jurés actifs : un président et un rapporteur.`
      : null;
  });

  /** Avertissement qui ne bloque pas : un projet à encadrant externe a besoin de 3 jurés. */
  protected readonly avertissement = computed(() => {
    const l = this.liste();
    return l?.encadrantExterne && !this.probleme() && this.actifsCoches() < JURES_AVEC_EXTERNE
      ? `Un projet de ${l.code} a un encadrant externe : son jury compte un président, un ` +
          `rapporteur et un examinateur, soit ${JURES_AVEC_EXTERNE} jurés autorisés. Avec moins de ` +
          `${JURES_AVEC_EXTERNE} jurés actifs, sa soutenance ne pourra pas être placée.`
      : null;
  });

  /** Groupes par département, filtrés par la recherche ; le département de la filière d'abord. */
  protected readonly groupes = computed<Groupe[]>(() => {
    const l = this.liste();
    if (!l) {
      return [];
    }
    const filtre = simplifier(this.recherche().trim());
    const groupes = new Map<string, JureVue[]>();
    for (const j of l.jures) {
      if (filtre && !simplifier(j.nom).includes(filtre)) {
        continue;
      }
      const titre = j.duDepartement
        ? `Département de la filière : ${l.departement}`
        : (j.departement ?? 'Sans département');
      groupes.set(titre, [...(groupes.get(titre) ?? []), j]);
    }
    return [...groupes].map(([titre, jures]) => ({ titre, jures }));
  });

  ngOnInit(): void {
    this.api.lire(this.data.filiereId).subscribe({
      next: (l) => {
        this.liste.set(l);
        this.coches.set(new Set(l.jures.filter((j) => j.autorise).map((j) => j.id)));
      },
      error: (e: unknown) => {
        this.lectureImpossible.set(true);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }

  protected basculer(id: number, coche: boolean): void {
    this.coches.update((c) => {
      const suivant = new Set(c);
      if (coche) {
        suivant.add(id);
      } else {
        suivant.delete(id);
      }
      return suivant;
    });
  }

  protected enregistrer(): void {
    if (this.probleme() || !this.liste()) {
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    this.api.enregistrer(this.data.filiereId, [...this.coches()]).subscribe({
      next: (l) => this.ref.close(l),
      error: (e: unknown) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurApi(e));
      },
    });
  }
}
