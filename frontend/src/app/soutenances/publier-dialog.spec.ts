import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { ControlesPublication } from './planning.api';
import { DonneesPublierDialog, PublierDialog } from './publier-dialog';

registerLocaleData(localeFr);

const data: DonneesPublierDialog = { planningId: 50, code: 'RT' };

function controles(partiel: Partial<ControlesPublication>): ControlesPublication {
  return {
    version: 4,
    soutenances: 3,
    blocages: [],
    avertissements: [],
    nonPlacees: [],
    ...partiel,
  };
}

describe('PublierDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  async function creer(reponse: ControlesPublication) {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [PublierDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: MAT_DIALOG_DATA, useValue: data },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(PublierDialog);
    fixture.detectChanges();
    http.expectOne('/api/plannings/50/publication').flush(reponse);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  const texte = (e: Element) => e.textContent!.replace(/\s+/g, ' ').trim();
  const boutons = (el: HTMLElement) =>
    [...el.querySelectorAll<HTMLButtonElement>('mat-dialog-actions button')].map(texte);

  afterEach(() => http.verify());

  it('donne chaque blocage avec sa raison, ce qu’il faut faire, et ne propose pas de publier', async () => {
    const { el } = await creer(
      controles({
        blocages: [
          {
            soutenanceId: 9,
            projet: 'Annuaire LDAP',
            date: '2027-06-14',
            heureDebut: '08:00:00',
            salle: 'Salle B',
            raison: "Ali Mahamat (président) n'est pas disponible à cette heure.",
            remede:
              'Déplacez la soutenance ou remplacez ce membre (boutons « Déplacer » et « Remplacer »).',
          },
          {
            soutenanceId: null,
            projet: 'Capteurs',
            date: null,
            heureDebut: null,
            salle: null,
            raison: "Ce projet a été attribué après la génération : il n'est pas dans le planning.",
            remede:
              'Générez à nouveau le planning (bouton « Générer à nouveau ») : cela efface les ' +
              'ajustements faits à la main.',
          },
        ],
        nonPlacees: [{ projetId: 7, sujet: 'Supervision réseau', abandonne: false }],
      }),
    );

    expect(texte(el.querySelector('.etat span')!)).toBe(
      "Publication impossible : 2 problèmes restent à corriger avec les données d'aujourd'hui.",
    );
    const items = [...el.querySelectorAll('.blocages > li')];
    expect(texte(items[0].querySelector('.quoi')!)).toBe(
      '« Annuaire LDAP » · lundi 14 juin, 08:00 · Salle B',
    );
    expect(texte(items[0].querySelector('.raison span')!)).toBe(
      "Ali Mahamat (président) n'est pas disponible à cette heure.",
    );
    expect(texte(items[1].querySelector('.remede')!)).toContain('cela efface les ajustements');
    // Un projet absent du planning n'a pas de soutenance où aller.
    expect(items[1].querySelector('button')).toBeNull();
    expect(el.querySelector('.non-placees')).toBeNull();
    expect(boutons(el)).toEqual(['Fermer']);

    const aller = items[0].querySelector<HTMLButtonElement>('button')!;
    expect(aller.getAttribute('aria-label')).toBe(
      'Aller à la soutenance « Annuaire LDAP » pour la corriger',
    );
    aller.click();
    expect(fermer).toHaveBeenCalledWith({ action: 'aller', soutenanceId: 9 });
  });

  it('demande de confirmer les soutenances non placées, nommées, avant de publier', async () => {
    const { fixture, el } = await creer(
      controles({
        avertissements: ['Les constats des soutenances non placées datent de la génération.'],
        nonPlacees: [
          { projetId: 7, sujet: 'Supervision réseau', abandonne: false },
          { projetId: 8, sujet: 'Capteurs', abandonne: true },
        ],
      }),
    );

    expect(texte(el.querySelector('.etat span')!)).toBe(
      "Aucune contrainte obligatoire n'est violée. 3 soutenances seront planifiées.",
    );
    expect(texte(el.querySelector('.avertissements')!)).toContain('datent de la génération');
    expect(texte(el.querySelector('.non-placees legend')!)).toBe('2 soutenances non placées');
    expect([...el.querySelectorAll('.non-placees li')].map(texte)).toEqual([
      '« Supervision réseau »',
      '« Capteurs » (projet abandonné)',
    ]);
    expect(texte(el.querySelector('#aide-confirmation')!)).toBe(
      'Elles resteront non planifiées. Cochez la case pour pouvoir publier.',
    );
    // Sans confirmation, « Publier » reste atteignable au clavier mais ne fait rien.
    const publier = el.querySelector<HTMLButtonElement>('button[type="submit"]')!;
    expect(publier.getAttribute('aria-disabled')).toBe('true');
    expect(publier.getAttribute('aria-describedby')).toBe('aide-confirmation');
    publier.click();
    expect(fermer).not.toHaveBeenCalled();

    el.querySelector<HTMLInputElement>('.non-placees input[type="checkbox"]')!.click();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(publier.getAttribute('aria-disabled')).not.toBe('true');
    publier.click();
    expect(fermer).toHaveBeenCalledWith({
      action: 'publier',
      version: 4,
      nonPlaceesConfirmees: [7, 8],
    });
  });

  it('publie aussitôt un planning sans soutenance non placée, et annonce le bouton des convocations', async () => {
    const { el } = await creer(controles({ soutenances: 1 }));

    expect(texte(el.querySelector('.etat span')!)).toBe(
      "Aucune contrainte obligatoire n'est violée. 1 soutenance sera planifiée.",
    );
    expect(texte(el)).toContain(
      'Les convocations ne partent pas toutes seules : le bouton « Envoyer les convocations » apparaîtra sous le planning publié.',
    );
    expect(boutons(el)).toEqual(['Annuler', 'lock Publier']);
    el.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    expect(fermer).toHaveBeenCalledWith({
      action: 'publier',
      version: 4,
      nonPlaceesConfirmees: [],
    });
  });

  it('refuse un planning sans soutenance placée et affiche l’erreur du serveur', async () => {
    const { el } = await creer(controles({ soutenances: 0 }));
    expect(texte(el.querySelector('.etat span')!)).toBe(
      "Aucune soutenance n'est placée : il n'y a rien à publier.",
    );
    expect(boutons(el)).toEqual(['Fermer']);
  });

  it('affiche le refus du serveur', async () => {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [PublierDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: MAT_DIALOG_DATA, useValue: data },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(PublierDialog);
    fixture.detectChanges();
    http
      .expectOne('/api/plannings/50/publication')
      .flush(
        { detail: 'Le planning de RT a déjà été publié par Brahim Oumar.' },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(texte(el.querySelector('[role="alert"]')!)).toBe(
      'Le planning de RT a déjà été publié par Brahim Oumar.',
    );
    expect(el.querySelector('app-chargement')).toBeNull();
  });
});
