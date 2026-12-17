import { DatePipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { messageErreurApi } from '../admin/messages';
import { AuthService } from '../core/auth/auth.service';
import { enregistrer } from '../sujets/sujets.api';
import {
  JalonVue,
  JalonsApi,
  LivrableVue,
  MesJalons as Suivi,
  ProjetSuivi,
  TAILLE_MAX_LIVRABLE,
} from './jalons.api';

/** Nombre de jours entre aujourd'hui (heure locale) et une date aaaa-mm-jj. */
export function joursAvant(date: string, maintenant: Date = new Date()): number {
  const [a, m, j] = date.split('-').map(Number);
  const cible = Date.UTC(a, m - 1, j);
  const jour = Date.UTC(maintenant.getFullYear(), maintenant.getMonth(), maintenant.getDate());
  return Math.round((cible - jour) / 86_400_000);
}

/** Taille lisible : « 850 Ko », « 1,4 Mo ». */
export function taille(octets: number): string {
  if (octets < 1024 * 1024) {
    return `${Math.max(1, Math.round(octets / 1024))} Ko`;
  }
  return `${(octets / (1024 * 1024)).toFixed(1).replace('.', ',')} Mo`;
}

/** Raison de refuser un fichier avant l'envoi ; null s'il peut partir. */
export function refus(fichier: File): string | null {
  const nom = fichier.name.toLowerCase();
  if (!nom.endsWith('.pdf') && !nom.endsWith('.zip')) {
    return 'Seuls les fichiers PDF ou ZIP sont acceptés.';
  }
  if (fichier.size === 0) {
    return 'Le fichier est vide.';
  }
  if (fichier.size > TAILLE_MAX_LIVRABLE) {
    return 'Le fichier dépasse 20 Mo.';
  }
  return null;
}

/**
 * « Jalons » : l'étudiant voit les jalons de sa filière et y dépose ses livrables (US-26, US-27) ;
 * l'encadrant voit les jalons des projets qu'il suit et télécharge leurs livrables. Chacun peut
 * déplier l'historique des versions (US-28). La prochaine échéance est mise en avant.
 */
@Component({
  selector: 'app-mes-jalons',
  imports: [DatePipe, MatButtonModule, MatIconModule],
  templateUrl: './mes-jalons.html',
  styleUrls: ['../admin/structure/structure.scss', './mes-jalons.scss'],
})
export class MesJalons implements OnInit {
  private readonly api = inject(JalonsApi);
  private readonly auth = inject(AuthService);
  private readonly notification = inject(MatSnackBar);

  protected readonly suivi = signal<Suivi | null>(null);
  protected readonly erreur = signal<string | null>(null);
  /** Historiques dépliés, repérés par « projet-jalon ». */
  private readonly deplies = signal<ReadonlySet<string>>(new Set());
  /** Jalon dont le dépôt est en cours d'envoi. */
  protected readonly envoi = signal<number | null>(null);
  protected readonly etudiant = computed(() => this.auth.utilisateur()?.role === 'ETUDIANT');
  protected readonly taille = taille;

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.erreur.set(null);
    this.api.mesJalons().subscribe({
      next: (s) => this.suivi.set(s),
      error: (e: unknown) => this.erreur.set(messageErreurApi(e)),
    });
  }

  /** Le premier jalon dont la date n'est pas passée. */
  protected prochain(jalons: JalonVue[]): JalonVue | undefined {
    return jalons.find((j) => !j.passe);
  }

  protected echeance(j: JalonVue): string {
    const n = joursAvant(j.dateLimite);
    if (n <= 0) {
      return "aujourd'hui";
    }
    return n === 1 ? 'demain' : `dans ${n} jours`;
  }

  /** Versions déposées par ce projet pour ce jalon, la plus récente d'abord. */
  protected versions(p: ProjetSuivi, j: JalonVue): LivrableVue[] {
    return p.livrables.filter((l) => l.jalonId === j.id);
  }

  protected ouvert(p: ProjetSuivi, j: JalonVue): boolean {
    return this.deplies().has(`${p.id}-${j.id}`);
  }

  /** Déplie ou replie l'historique des versions (US-28). */
  protected basculer(p: ProjetSuivi, j: JalonVue): void {
    const cle = `${p.id}-${j.id}`;
    this.deplies.update((d) => {
      const suite = new Set(d);
      if (!suite.delete(cle)) {
        suite.add(cle);
      }
      return suite;
    });
  }

  protected choisir(j: JalonVue, p: ProjetSuivi, champ: HTMLInputElement): void {
    const fichier = champ.files?.[0];
    champ.value = '';
    if (!fichier) {
      return;
    }
    const raison = refus(fichier);
    if (raison) {
      this.notification.open(raison, 'Fermer', { duration: 8000 });
      return;
    }
    this.envoi.set(j.id);
    this.api.deposer(j.id, fichier).subscribe({
      next: (l) => {
        this.envoi.set(null);
        this.suivi.update((s) =>
          s
            ? {
                ...s,
                filieres: s.filieres.map((f) => ({
                  ...f,
                  projets: f.projets.map((x) =>
                    x.id === p.id ? { ...x, livrables: [l, ...x.livrables] } : x,
                  ),
                })),
              }
            : s,
        );
        this.notification.open(
          `« ${l.nomFichier} » déposé (version ${l.version})` +
            (l.enRetard ? ', en retard' : '') +
            '. Votre encadrant est prévenu par e-mail.',
          'OK',
          { duration: 6000 },
        );
      },
      error: (e: unknown) => {
        this.envoi.set(null);
        this.notification.open(messageErreurApi(e), 'Fermer', { duration: 8000 });
      },
    });
  }

  protected telecharger(l: LivrableVue): void {
    this.api.telecharger(l.id).subscribe({
      next: (contenu) => enregistrer({ nom: l.nomFichier, contenu }),
      error: (e: unknown) =>
        this.notification.open(messageErreurApi(e), 'Fermer', { duration: 8000 }),
    });
  }
}
