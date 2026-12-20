import { DatePipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';
import { messageErreurApi } from '../admin/messages';
import { MAX_VOEUX, MesVoeux, SujetVoeu, VoeuxApi } from './voeux.api';
import { EnTeteCarte } from '../commun/en-tete-carte';
import { EtatVide } from '../commun/etat-vide';

/**
 * « Mes vœux » : le groupe de l'étudiant classe de 1 à 5 sujets par ordre de préférence, jusqu'à
 * la date limite de sa filière (US-22). Un binôme partage la liste.
 */
@Component({
  selector: 'app-voeux',
  imports: [
    DatePipe,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatSelectModule,
    MatTooltipModule,
    RouterLink,
    EnTeteCarte,
    EtatVide,
  ],
  templateUrl: './voeux.html',
  styleUrls: ['../admin/structure/structure.scss', './voeux.scss'],
})
export class Voeux implements OnInit {
  private readonly api = inject(VoeuxApi);
  private readonly notification = inject(MatSnackBar);

  protected readonly max = MAX_VOEUX;
  protected readonly etat = signal<MesVoeux | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly envoi = signal(false);
  /** Classement en cours d'édition, du préféré au moins désiré. */
  protected readonly classement = signal<SujetVoeu[]>([]);

  /** Sujets que l'on peut encore ajouter. */
  protected readonly restants = computed(() => {
    const choisis = new Set(this.classement().map((s) => s.id));
    return (this.etat()?.proposables ?? []).filter((s) => !choisis.has(s.id));
  });

  protected readonly modifie = computed(() => {
    const enregistres = (this.etat()?.voeux ?? []).map((v) => v.sujet.id);
    const courants = this.classement().map((s) => s.id);
    return enregistres.join(',') !== courants.join(',');
  });

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.etat().subscribe({
      next: (e) => this.afficher(e),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  protected ajouter(sujet: SujetVoeu | null): void {
    if (sujet && this.classement().length < MAX_VOEUX) {
      this.classement.update((l) => [...l, sujet]);
    }
  }

  protected deplacer(index: number, sens: -1 | 1): void {
    this.classement.update((l) => {
      const copie = [...l];
      [copie[index], copie[index + sens]] = [copie[index + sens], copie[index]];
      return copie;
    });
  }

  protected retirer(index: number): void {
    this.classement.update((l) => l.filter((_, i) => i !== index));
  }

  protected annulerModifications(): void {
    this.classement.set((this.etat()?.voeux ?? []).map((v) => v.sujet));
  }

  protected enregistrer(): void {
    const e = this.etat();
    if (!e || this.classement().length === 0) {
      return;
    }
    this.envoi.set(true);
    this.erreur.set(null);
    this.api
      .enregistrer(
        e.version,
        this.classement().map((s) => s.id),
      )
      .subscribe({
        next: (maj) => {
          this.envoi.set(false);
          this.afficher(maj);
          this.notification.open(
            e.camarade
              ? `Vœux enregistrés. ${e.camarade} est prévenu par e-mail.`
              : 'Vœux enregistrés.',
            'OK',
            { duration: 5000 },
          );
        },
        error: (err: unknown) => {
          this.envoi.set(false);
          this.erreur.set(messageErreurApi(err));
        },
      });
  }

  private afficher(e: MesVoeux): void {
    this.etat.set(e);
    this.classement.set(e.voeux.map((v) => v.sujet));
  }
}
